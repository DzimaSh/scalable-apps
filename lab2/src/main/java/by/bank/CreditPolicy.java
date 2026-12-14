package by.bank;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface CreditPolicy {
    List<Payment> schedule(BigDecimal amount, BigDecimal rate, LocalDate start, int months, String type);
}
