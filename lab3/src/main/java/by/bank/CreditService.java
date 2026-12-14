package by.bank;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static java.math.BigDecimal.ONE;
import static java.math.BigDecimal.ZERO;
import static java.math.MathContext.DECIMAL128;
import static java.math.RoundingMode.HALF_UP;

@Service
public class CreditService implements CreditPolicy {
    private static final BigDecimal MONTHLY_DIVISOR = BigDecimal.valueOf(1200);

    @Override
    public List<Payment> schedule(BigDecimal amount, BigDecimal rate, LocalDate start,
                                  int months, String type) {
        boolean annuity = "ANNUITY".equals(type);
        BigDecimal installment = annuity ? annuityPayment(amount, rate, months) : ZERO;
        BigDecimal debt = amount;
        List<Payment> payments = new ArrayList<>();
        for (int month = 1; month <= months; month++) {
            BigDecimal interest = debt.multiply(rate).divide(MONTHLY_DIVISOR, 2, HALF_UP);
            BigDecimal principal = ZERO;
            // Последний платёж закрывает долг с учётом округления предыдущих платежей.
            if (month == months) {
                principal = debt;
            } else if (annuity) {
                // Даже при высокой ставке оставляем по копейке на каждый будущий платёж.
                BigDecimal reserve = BigDecimal.valueOf(months - month, 2);
                principal = installment.subtract(interest).min(debt.subtract(reserve));
            }
            debt = debt.subtract(principal);
            payments.add(new Payment(start.plusMonths(month), principal, interest, debt));
        }
        return payments;
    }

    private BigDecimal annuityPayment(BigDecimal amount, BigDecimal rate, int months) {
        BigDecimal i = rate.divide(MONTHLY_DIVISOR, DECIMAL128);
        BigDecimal factor = ONE.add(i).pow(months, DECIMAL128);
        return amount.multiply(i).multiply(factor).divide(factor.subtract(ONE), 2, HALF_UP);
    }
}
