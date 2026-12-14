package by.clients;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Client(
        Long id,
        @NotBlank @Size(max = 60) @Pattern(regexp = NAME) String lastName,
        @NotBlank @Size(max = 60) @Pattern(regexp = NAME) String firstName,
        @NotBlank @Size(max = 60) @Pattern(regexp = NAME) String middleName,
        @NotNull @Past LocalDate birthDate,
        @NotBlank @Pattern(regexp = "[A-Z]{2}") String passportSeries,
        @NotBlank @Pattern(regexp = "[0-9]{7}") String passportNumber,
        @NotBlank @Size(max = 150) @Pattern(regexp = TEXT) String issuedBy,
        @NotNull @PastOrPresent LocalDate issueDate,
        @NotBlank @Pattern(regexp = "[0-9]{7}[A-Z][0-9]{3}[A-Z]{2}[0-9]") String personalNumber,
        @NotBlank @Size(max = 150) @Pattern(regexp = TEXT) String birthPlace,
        @NotBlank @Size(max = 60) String city,
        @NotBlank @Size(max = 150) @Pattern(regexp = TEXT) String address,
        @Pattern(regexp = "\\+375 [0-9]{2} [0-9]{3}-[0-9]{2}-[0-9]{2}") String homePhone,
        @Pattern(regexp = "\\+375 (25|29|33|44) [0-9]{3}-[0-9]{2}-[0-9]{2}") String mobilePhone,
        @Email @Size(max = 150) @Pattern(regexp = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+") String email,
        @Size(max = 150) @Pattern(regexp = TEXT) String employer,
        @Size(max = 150) @Pattern(regexp = TEXT) String jobTitle,
        @NotBlank @Size(max = 60) String registrationCity,
        @NotBlank @Size(max = 60) String maritalStatus,
        @NotBlank @Size(max = 60) String citizenship,
        @NotBlank @Size(max = 60) String disability,
        @NotNull Boolean pensioner,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal income
) {
    private static final String NAME = "\\p{L}+(?:[ '’\\-]\\p{L}+)*";
    private static final String TEXT = ".*\\p{L}.*";

    @AssertTrue
    @JsonIgnore
    public boolean isIssueDateValid() {
        return birthDate == null || issueDate == null || !issueDate.isBefore(birthDate);
    }
}
