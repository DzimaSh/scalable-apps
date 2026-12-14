package by.bank;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static by.bank.Ledger.*;
import static java.math.RoundingMode.HALF_UP;
import static java.time.temporal.ChronoUnit.DAYS;
import static java.time.temporal.ChronoUnit.MONTHS;

@Service
@Transactional
public class Bank implements ApplicationRunner {
    private final JdbcTemplate db;
    private final Clients clients;
    private final Ledger ledger;
    private final Optional<CreditPolicy> credits;
    private final boolean atm;
    private final String demoName;
    private final DataClassRowMapper<Contract> mapper = new DataClassRowMapper<>(Contract.class);

    Bank(JdbcTemplate db, Clients clients, Ledger ledger, Optional<CreditPolicy> credits,
         Optional<AtmEnabled> atm, @Value("${bank.demo-name:}") String demoName) {
        this.db = db;
        this.clients = clients;
        this.ledger = ledger;
        this.credits = credits;
        this.atm = atm.isPresent();
        this.demoName = demoName;
    }

    @Override
    public void run(ApplicationArguments args) {
        ledger.init(today(), new BigDecimal(credits.isPresent() ? "100000000000" : "1000000"));
        if (credits.isPresent()) {
            db.update("""
                insert into products values
                ('ANNUITY','Потребительский · аннуитет',16.94,12,'2400','2470'),
                ('BULLET','Овердрафт · долг в конце срока',14.00,12,'2400','2470')
                """);
        }
        String holder = demoName.isBlank() ? clients.name(1) : demoName;
        demo("Д-001", "DEMAND", 5000, holder);
        demo("Д-002", "FIXED", 10000, holder);
        if (credits.isPresent()) {
            demo("К-001", "ANNUITY", 12000, holder);
            demo("К-002", "BULLET", 3000, holder);
        }
    }

    private void demo(String number, String product, int amount, String holder) {
        var p = db.queryForMap("select months,rate from products where code=?", product);
        int months = (int) p.get("months");
        open(new ApplicationForm(number, 1, product, "BYN", today(), today().plusMonths(months),
                months, BigDecimal.valueOf(amount), (BigDecimal) p.get("rate")), holder, atm);
    }

    public LocalDate today() {
        return db.queryForObject("select day_date from business_day", LocalDate.class);
    }

    // Блокировка одной строки сериализует списания, открытие и закрытие дня.
    private LocalDate lockDay() {
        return db.queryForObject("select day_date from business_day for update", LocalDate.class);
    }

    public long open(ApplicationForm f) {
        String holder = clients.name(f.clientId());
        lockDay();
        return open(f, holder, false);
    }

    private long open(ApplicationForm f, String holder, boolean onCard) {
        if (!today().equals(f.start()) || !f.start().plusMonths(f.months()).equals(f.end())) {
            throw new IllegalArgumentException("Проверьте банковский день и дату окончания договора.");
        }
        var product = db.queryForList("select * from products where code=?", f.product());
        if (product.isEmpty() || !"BYN".equals(f.currency())) {
            throw new IllegalArgumentException("Выберите программу и валюту из справочника.");
        }
        var p = product.get(0);
        boolean credit = "2400".equals(p.get("principal"));
        if (credit && ledger.balance(FUND).min(ledger.balance(CORR)).compareTo(f.amount()) < 0) {
            throw new IllegalArgumentException("Недостаточно средств для выдачи кредита.");
        }
        long id = db.queryForObject("select next value for contract_ids", Long.class);
        String main = ledger.account((String) p.get("principal"), id, holder);
        String interest = ledger.account((String) p.get("interest"), id, holder);
        String card = credit ? ledger.account("3014", id, holder) : null;
        db.update("""
            insert into contracts(id,number,client_id,product,currency,amount,rate,months,
                                  start_date,end_date,principal,interest,card_account)
            values(?,?,?,?,?,?,?,?,?,?,?,?,?)
            """, id, f.number(), f.clientId(), f.product(), f.currency(), f.amount(), f.rate(),
                f.months(), f.start(), f.end(), main, interest, card);
        if (credit) {
            ledger.post(f.start(), FUND, CORR, f.amount(), "Выделение средств · " + f.number());
            ledger.post(f.start(), main, card, f.amount(), "Выдача кредита на счёт · " + f.number());
            if (!onCard) ledger.post(f.start(), card, CASH, f.amount(), "Получение наличных · " + f.number());
        } else {
            ledger.post(f.start(), CASH, main, f.amount(), "Внесение вклада · " + f.number());
            ledger.post(f.start(), CORR, FUND, f.amount(), "Пополнение фонда · " + f.number());
        }
        return id;
    }

    private Contract contract(long id) {
        return db.query("select * from contracts where id=?", mapper, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Договор не найден."));
    }

    public List<Payment> schedule(long id) {
        Contract c = contract(id);
        if (c.deposit()) throw new IllegalArgumentException("Выберите кредитный договор.");
        return schedule(c);
    }

    private List<Payment> schedule(Contract c) {
        return credits.orElseThrow().schedule(c.amount(), c.rate(), c.startDate(), c.months(), c.product());
    }

    public LocalDate closeDays(int days) {
        if (days < 1 || days > 366) throw new IllegalArgumentException("Допустимо от 1 до 366 дней.");
        LocalDate start = lockDay();
        for (Contract c : db.query("select * from contracts where closed_on is null order by id", mapper)) {
            LocalDate until = start.plusDays(days);
            if (c.deposit()) {
                for (LocalDate day = start.plusDays(1); !day.isAfter(until) && !day.isAfter(c.endDate());
                     day = day.plusDays(1)) {
                    accrue(c, day);
                }
            } else {
                for (Payment p : schedule(c)) {
                    if (p.date().isAfter(start) && !p.date().isAfter(until)) repay(c, p);
                }
            }
        }
        db.update("update business_day set day_date=?", start.plusDays(days));
        return today();
    }

    // Округляем накопленный итог, чтобы не терять копейки при ежедневном начислении.
    private BigDecimal accrued(Contract c, LocalDate date) {
        long days = DAYS.between(c.startDate(), date);
        return c.amount().multiply(c.rate()).multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(36500), 2, HALF_UP);
    }

    private void accrue(Contract c, LocalDate day) {
        BigDecimal delta = accrued(c, day).subtract(accrued(c, day.minusDays(1)));
        ledger.post(day, FUND, c.interest(), delta, "Проценты по вкладу · " + c.number());
        long months = MONTHS.between(c.startDate().withDayOfMonth(1), day.withDayOfMonth(1));
        if (day.equals(c.endDate())) {
            returnDeposit(c, day);
        } else if (c.product().equals("DEMAND") && c.startDate().plusMonths(months).equals(day)) {
            payInterest(c, day);
        }
    }

    private void payInterest(Contract c, LocalDate day) {
        ledger.post(day, c.interest(), CASH, ledger.balance(c.interest()), "Выплата процентов · " + c.number());
    }

    public void recall(long id) {
        LocalDate day = lockDay();
        Contract c = contract(id);
        if (c.closedOn() != null || !"DEMAND".equals(c.product())) {
            throw new IllegalArgumentException("Можно отозвать только действующий вклад до востребования.");
        }
        returnDeposit(c, day);
    }

    private void returnDeposit(Contract c, LocalDate day) {
        payInterest(c, day);
        ledger.post(day, FUND, CORR, c.amount(), "Возврат из фонда · " + c.number());
        ledger.post(day, c.principal(), CASH, c.amount(), "Возврат вклада · " + c.number());
        db.update("update contracts set closed_on=? where id=?", day, c.id());
    }

    private void repay(Contract c, Payment p) {
        ledger.post(p.date(), c.interest(), FUND, p.interest(), "Начисление процентов · " + c.number());
        ledger.post(p.date(), CASH, c.interest(), p.interest(), "Оплата процентов · " + c.number());
        ledger.post(p.date(), CASH, c.principal(), p.principal(), "Погашение долга · " + c.number());
        ledger.post(p.date(), CORR, FUND, p.principal(), "Возврат средств в фонд · " + c.number());
        if (p.remaining().signum() == 0) {
            db.update("update contracts set closed_on=? where id=?", p.date(), c.id());
        }
    }

    public BigDecimal creditBalance(long contractId) {
        return ledger.balance(contract(contractId).cardAccount());
    }

    public BigDecimal depositBalance(long clientId) {
        return db.queryForObject("""
                select coalesce(sum(b.balance),0) from contracts c join balances b on b.number=c.principal
                where c.client_id=? and c.card_account is null and c.closed_on is null
                """, BigDecimal.class, clientId);
    }

    public BigDecimal spend(long contractId, BigDecimal amount, String description, boolean payment) {
        LocalDate day = lockDay();
        Contract c = contract(contractId);
        String destination = payment ? CORR : CASH;
        BigDecimal available = ledger.balance(c.cardAccount());
        if (amount.signum() <= 0 || available.compareTo(amount) < 0) {
            throw new IllegalArgumentException("Недостаточно средств для операции.");
        }
        // После погашения договора клиенту доступны неиспользованные средства на карте.
        if (c.closedOn() != null) {
            ledger.post(day, c.cardAccount(), destination, amount, description + " · " + c.number());
        } else {
            ledger.post(day, c.cardAccount(), c.principal(), amount, "Списание с карты · " + c.number());
            ledger.post(day, c.principal(), destination, amount, description + " · " + c.number());
        }
        return available.subtract(amount);
    }

    public boolean hasAtm() {
        return atm;
    }
}
