package by.clients;

import java.util.List;

final class ClientCases {
    static final List<String> REQUIRED = List.of("lastName", "firstName", "middleName", "birthDate",
            "passportSeries", "passportNumber", "issuedBy", "issueDate", "personalNumber", "birthPlace",
            "city", "address", "registrationCity", "maritalStatus", "citizenship", "disability", "pensioner");

    static final List<String> OPTIONAL = List.of("homePhone", "mobilePhone", "email", "employer", "jobTitle", "income");

    static final String[][] INVALID = {
            {"lastName", "1234"}, {"firstName", " "}, {"middleName", "123"},
            {"birthDate", "текст"}, {"birthDate", "2015-02-31"}, {"birthDate", "2015-02-29"},
            {"birthDate", "2999-01-01"}, {"issueDate", "2015-02-29"}, {"issueDate", "1999-01-01"},
            {"issueDate", "2999-01-01"}, {"passportSeries", "12"}, {"passportNumber", "123456a"},
            {"personalNumber", "30101011123456"}, {"homePhone", "+375 17 111-22"},
            {"mobilePhone", "+375 12 111-22-33"}, {"email", "bad-email"}, {"income", "-1"},
            {"income", "1.234"}, {"address", "  "}, {"issuedBy", "123"}, {"birthPlace", "--"},
            {"employer", "..."}, {"jobTitle", "1234"}
    };
}
