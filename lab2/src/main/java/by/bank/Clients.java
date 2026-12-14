package by.bank;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class Clients {
    record Person(long id, String lastName, String firstName, String middleName) {
        String name() {
            return lastName + " " + firstName + " " + middleName;
        }
    }

    private final RestClient rest;

    Clients(@Value("${bank.clients}") String url) {
        rest = RestClient.create(url);
    }

    Person[] list() {
        try {
            return rest.get().retrieve().body(Person[].class);
        } catch (RestClientException e) {
            throw new IllegalArgumentException("Проверьте запуск модуля «Клиенты» на порту 8081.");
        }
    }

    String name(long id) {
        try {
            return rest.get().uri("/{id}", id).retrieve().body(Person.class).name();
        } catch (RestClientException e) {
            throw new IllegalArgumentException("Не удалось получить клиента. Обновите список и проверьте ЛР1.");
        }
    }
}
