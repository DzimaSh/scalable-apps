package by.bank;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

@Component
class Ledger {
    static final String CASH = number("1010", 1);
    static final String CORR = number("1201", 2);
    static final String FUND = number("7327", 3);
    private final JdbcTemplate db;

    Ledger(JdbcTemplate db) {
        this.db = db;
    }

    static String number(String code, long serial) {
        String base = code + "%08d".formatted(serial);
        int sum = 0;
        for (int i = 0; i < base.length(); i++) {
            sum += (base.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return base + (10 - sum % 10) % 10;
    }

    String account(String code, long serial, String holder) {
        String number = number(code, serial);
        db.update("insert into accounts(number,code,holder) values(?,?,?)", number, code, holder);
        return number;
    }

    void init(LocalDate day, BigDecimal capital) {
        account("1010", 1, "Касса");
        account("1201", 2, "Корреспондентский счёт");
        account("7327", 3, "Фонд развития банка");
        BigDecimal half = capital.divide(BigDecimal.valueOf(2));
        post(day, CASH, FUND, half, "Начальный капитал в кассе");
        post(day, CORR, FUND, half, "Начальный капитал на корреспондентском счёте");
    }

    BigDecimal balance(String number) {
        return db.queryForObject("select balance from balances where number=?", BigDecimal.class, number);
    }

    // Все три изменения входят в транзакцию банковской операции.
    void post(LocalDate day, String debit, String credit, BigDecimal amount, String description) {
        if (amount.signum() == 0) return;
        if ((CASH.equals(credit) || CORR.equals(credit)) && balance(credit).compareTo(amount) < 0) {
            throw new IllegalArgumentException("Недостаточно средств на счёте банка " + credit);
        }
        db.update("insert into journal(day_date,description,debit,credit,amount) values(?,?,?,?,?)",
                day, description, debit, credit, amount);
        db.update("update accounts set debit=debit+? where number=?", amount, debit);
        db.update("update accounts set credit=credit+? where number=?", amount, credit);
    }
}
