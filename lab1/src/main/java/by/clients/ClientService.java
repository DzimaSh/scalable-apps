package by.clients;

import jakarta.validation.Valid;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@Service
@Validated
public class ClientService {
    private final JdbcClient db;

    public ClientService(JdbcClient db) {
        this.db = db;
    }

    public Map<String, List<String>> options() {
        return Map.of(
                "cities", db.sql("SELECT name FROM cities ORDER BY name").query(String.class).list(),
                "statuses", db.sql("SELECT name FROM marital_statuses ORDER BY name").query(String.class).list(),
                "citizenships", db.sql("SELECT name FROM citizenships ORDER BY name").query(String.class).list(),
                "disabilities", db.sql("SELECT name FROM disabilities ORDER BY name").query(String.class).list()
        );
    }

    public List<Client> list() {
        return db.sql("SELECT * FROM clients ORDER BY LOWER(last_name), LOWER(first_name), id")
                .query(Client.class).list();
    }

    public Client get(long id) {
        return db.sql("SELECT * FROM clients WHERE id = ?").param(id)
                .query(Client.class).optional().orElseThrow();
    }

    public Client add(@Valid Client client) {
        var key = new GeneratedKeyHolder();
        db.sql("""
                INSERT INTO clients (last_name, first_name, middle_name, birth_date, passport_series,
                    passport_number, issued_by, issue_date, personal_number, birth_place, city,
                    address, home_phone, mobile_phone, email, employer, job_title, registration_city,
                    marital_status, citizenship, disability, pensioner, income)
                VALUES (:lastName, :firstName, :middleName, :birthDate, :passportSeries,
                    :passportNumber, :issuedBy, :issueDate, :personalNumber, :birthPlace, :city,
                    :address, :homePhone, :mobilePhone, :email, :employer, :jobTitle, :registrationCity,
                    :maritalStatus, :citizenship, :disability, :pensioner, :income)
                """).paramSource(client).update(key, "id");
        return get(key.getKey().longValue());
    }

    public Client update(long id, @Valid Client client) {
        int count = db.sql("""
                UPDATE clients SET last_name = :lastName, first_name = :firstName,
                    middle_name = :middleName, birth_date = :birthDate, passport_series = :passportSeries,
                    passport_number = :passportNumber, issued_by = :issuedBy, issue_date = :issueDate,
                    personal_number = :personalNumber, birth_place = :birthPlace, city = :city,
                    address = :address, home_phone = :homePhone, mobile_phone = :mobilePhone,
                    email = :email, employer = :employer, job_title = :jobTitle, registration_city = :registrationCity,
                    marital_status = :maritalStatus, citizenship = :citizenship, disability = :disability,
                    pensioner = :pensioner, income = :income WHERE id = %d
                """.formatted(id)).paramSource(client).update();
        if (count == 0) throw new NoSuchElementException();
        return get(id);
    }

    public void delete(long id) {
        if (db.sql("DELETE FROM clients WHERE id = ?").param(id).update() == 0) {
            throw new NoSuchElementException();
        }
    }
}
