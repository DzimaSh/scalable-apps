package by.bank;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CreditServiceTest {
    private final CreditService credits = new CreditService();
    private final LocalDate start = LocalDate.of(2028, 1, 31);
    private final BigDecimal amount = new BigDecimal("1000.00");
    private final BigDecimal rate = new BigDecimal("12.00");

    @Test
    void annuityKeepsTheOriginalDayAndSettlesRoundingOnTheFinalPayment() {
        var plan = credits.schedule(amount, rate, start, 3, "ANNUITY");

        assertThat(plan).extracting(Payment::date).containsExactly(
                LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 31), LocalDate.of(2028, 4, 30));
        assertThat(plan).extracting(Payment::interest).containsExactly(
                new BigDecimal("10.00"), new BigDecimal("6.70"), new BigDecimal("3.37"));
        assertThat(plan).extracting(Payment::total).containsExactly(
                new BigDecimal("340.02"), new BigDecimal("340.02"), new BigDecimal("340.03"));
        assertThat(plan.get(2).remaining()).isZero();
    }

    @Test
    void bulletRepaysPrincipalOnlyOnTheLastDate() {
        var plan = credits.schedule(amount, rate, start, 3, "BULLET");

        assertThat(plan).extracting(Payment::remaining)
                .containsExactly(amount, amount, new BigDecimal("0.00"));
        assertThat(plan).extracting(Payment::total).containsExactly(
                new BigDecimal("10.00"), new BigDecimal("10.00"), new BigDecimal("1010.00"));
    }

    @Test
    void accumulatedRoundingCannotOverpayTheDebt() {
        var principal = new BigDecimal("102.37");
        var plan = credits.schedule(principal, new BigDecimal("99.44"), start, 60, "ANNUITY");

        assertThat(plan).hasSize(60);
        assertThat(plan).allSatisfy(p -> assertThat(p.principal()).isPositive());
        assertThat(plan.stream().map(Payment::principal).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(principal);
        assertThat(plan.get(59).remaining()).isZero();
    }
}
