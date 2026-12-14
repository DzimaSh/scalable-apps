package by.clients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

@Component
public class DemoClients implements CommandLineRunner {
    private final ClientService clients;
    private final String[] student;

    public DemoClients(ClientService clients, @Value("${student.name:Шушкевич Дмитрий Витальевич}") String fullName) {
        this.clients = clients;
        this.student = fullName.strip().split("\\s+", 3);
        if (student.length != 3) throw new IllegalArgumentException("Укажите фамилию, имя и отчество.");
    }

    @Override
    public void run(String... args) {
        add(1, student[0], student[1], student[2], "Минск");
        add(2, "Андреева", "Анна", "Олеговна", "Брест");
        add(3, "Козлов", "Артём", "Игоревич", "Витебск");
        add(4, "Миронова", "Ольга", "Ивановна", "Гродно");
        add(5, "Романов", "Алексей", "Петрович", "Могилёв");
    }

    private void add(int n, String surname, String name, String patronymic, String city) {
        clients.add(new Client(null, surname, name, patronymic, LocalDate.of(2001, 1, n),
                "MP", "000000" + n, "Учебный отдел", LocalDate.of(2021, 1, n),
                "30" + n + "0101A00" + n + "PB0", city, city, "ул. Учебная, д. " + n,
                "+375 17 000-00-0" + n, "+375 29 000-00-0" + n, "client" + n + "@example.org",
                "Учебный банк", "Специалист", city, "Не в браке", "Беларусь", "Нет",
                false, new BigDecimal("1500.00")));
    }
}
