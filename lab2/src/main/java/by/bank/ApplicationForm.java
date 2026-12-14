package by.bank;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ApplicationForm(
        @NotBlank @Pattern(regexp = "[A-Za-zА-Яа-яЁё0-9][A-Za-zА-Яа-яЁё0-9/-]{0,23}") String number,
        @Positive long clientId,
        @NotBlank String product,
        @NotBlank String currency,
        @NotNull LocalDate start,
        @NotNull LocalDate end,
        @Min(1) @Max(60) int months,
        @NotNull @DecimalMin("100") @Digits(integer = 9, fraction = 2) BigDecimal amount,
        @NotNull @DecimalMin("0.01") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal rate
) {}
