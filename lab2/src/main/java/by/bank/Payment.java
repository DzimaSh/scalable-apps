package by.bank;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDate;

public record Payment(LocalDate date, BigDecimal principal, BigDecimal interest, BigDecimal remaining) {
    @JsonProperty
    public BigDecimal total() {
        return principal.add(interest);
    }
}
