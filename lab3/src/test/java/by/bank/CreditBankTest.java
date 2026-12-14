package by.bank;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static by.bank.Ledger.CASH;
import static by.bank.Ledger.FUND;
import static java.time.temporal.ChronoUnit.DAYS;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "bank.demo-name=Иванов Иван Иванович")
@Transactional
class CreditBankTest {
    @Autowired Bank bank;
    @Autowired Ledger ledger;
    @Autowired JdbcTemplate db;

    @ParameterizedTest
    @ValueSource(strings = {"ANNUITY", "BULLET"})
    void creditIsPaidOutAndRepaidOnSchedule(String product) {
        assertThat(db.queryForObject("select count(*) from balances", Integer.class))
                .isGreaterThanOrEqualTo(10);
        assertThat(db.queryForObject("""
                select sum(amount) from journal where credit=? and description like 'Начальный капитал%'
                """, BigDecimal.class, FUND)).isEqualByComparingTo("100000000000");
        // Начальный капитал плюс 15 000 BYN по вкладам за вычетом 15 000 BYN по кредитам.
        assertThat(ledger.balance(FUND)).isEqualByComparingTo("100000000000");

        var c = db.queryForObject("select * from contracts where product=?",
                new DataClassRowMapper<>(Contract.class), product);
        assertThat(ledger.balance(c.principal())).isEqualByComparingTo(c.amount());
        assertThat(ledger.balance(c.cardAccount())).isZero();
        assertThat(db.queryForObject("select amount from journal where debit=? and credit=?",
                BigDecimal.class, c.cardAccount(), CASH)).isEqualByComparingTo(c.amount());

        var plan = bank.schedule(c.id());
        assertThat(plan).hasSize(c.months());
        for (Payment p : plan) {
            bank.closeDays((int) DAYS.between(bank.today(), p.date()));
            assertThat(ledger.balance(c.principal())).isEqualByComparingTo(p.remaining());
            assertThat(ledger.balance(c.interest())).isZero();
            assertThat(db.queryForObject("""
                    select sum(amount) from journal
                    where day_date=? and debit=? and credit in (?,?)
                    """, BigDecimal.class, p.date(), CASH, c.principal(), c.interest()))
                    .isEqualByComparingTo(p.total());
            assertThat(db.queryForObject("select sum(debit-credit) from balances", BigDecimal.class))
                    .isZero();
        }
        assertThat(ledger.balance(c.principal())).isZero();
        assertThat(db.queryForObject("select closed_on from contracts where id=?",
                LocalDate.class, c.id())).isEqualTo(c.endDate());
    }
}
