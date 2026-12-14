package by.bank;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import static java.time.temporal.ChronoUnit.DAYS;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "bank.demo-name=Иванов Иван Иванович")
@Transactional
class DepositTest {
    @Autowired Bank bank;
    @Autowired Ledger ledger;
    @Autowired JdbcTemplate db;

    @Test
    void createsBalancedAccountsWithControlDigit() {
        var accounts = db.queryForList("select number from accounts", String.class);
        assertThat(accounts).hasSize(7).doesNotHaveDuplicates();
        for (String number : accounts) {
            assertThat(number).matches("[0-9]{13}");
            int sum = 0;
            for (int i = 0; i < number.length(); i++) {
                sum += Character.digit(number.charAt(i), 10) * (i % 2 == 0 ? 1 : 3);
            }
            assertThat(sum % 10).isZero();
        }
        assertThat(ledger.balance(Ledger.FUND)).isEqualByComparingTo("1015000");
        assertThat(bank.depositBalance(1)).isEqualByComparingTo("15000");
    }

    @Test
    void interestIsPaidOnTheAnniversaryOrOnMaturity() {
        LocalDate start = bank.today();
        bank.closeDays(1);
        assertThat(ledger.balance(Ledger.number("3470", 1))).isEqualByComparingTo("0.41");
        assertThat(ledger.balance(Ledger.number("3471", 2))).isEqualByComparingTo("3.23");
        bank.closeDays((int) DAYS.between(bank.today(), start.plusMonths(1)));
        assertThat(ledger.balance(Ledger.number("3470", 1))).isZero();
        assertThat(ledger.balance(Ledger.number("3471", 2))).isPositive();
        bank.closeDays((int) DAYS.between(bank.today(), start.plusYears(1)));
        assertThat(bank.depositBalance(1)).isZero();
        assertThat(ledger.balance(Ledger.number("3471", 2))).isZero();
        assertThat(db.queryForObject("select sum(debit-credit) from accounts", BigDecimal.class)).isZero();
        assertThat(db.queryForObject("select count(*) from contracts where closed_on is null", Integer.class)).isZero();
    }

    @Test
    void demandCanBeRecalledOnceIncludingAccruedInterest() {
        bank.closeDays(1);
        bank.recall(1);
        assertThat(bank.depositBalance(1)).isEqualByComparingTo("10000");
        assertThat(ledger.balance(Ledger.number("3470", 1))).isZero();
        assertThat(ledger.balance(Ledger.CASH)).isEqualByComparingTo("509999.59");
        assertThatThrownBy(() -> bank.recall(1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fixedCannotBeRecalled() {
        assertThatThrownBy(() -> bank.recall(2)).isInstanceOf(IllegalArgumentException.class);
        assertThat(bank.depositBalance(1)).isEqualByComparingTo("15000");
    }

    @Test
    void doesNotAllowCashOverdraft() {
        BigDecimal cash = ledger.balance(Ledger.CASH);
        assertThatThrownBy(() -> ledger.post(bank.today(), Ledger.FUND, Ledger.CASH,
                cash.add(BigDecimal.ONE), "Выдача")).isInstanceOf(IllegalArgumentException.class);
        assertThat(ledger.balance(Ledger.CASH)).isEqualByComparingTo(cash);
    }
}
