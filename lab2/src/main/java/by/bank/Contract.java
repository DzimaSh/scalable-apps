package by.bank;

import java.math.BigDecimal;
import java.time.LocalDate;

record Contract(long id, String number, String product, LocalDate startDate, LocalDate endDate,
                int months, BigDecimal amount, BigDecimal rate, String principal, String interest,
                String cardAccount, LocalDate closedOn) {
    boolean deposit() {
        return cardAccount == null;
    }
}
