package by.clients;

import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/clients")
public class ClientsController {
    private final ClientService clients;

    public ClientsController(ClientService clients) {
        this.clients = clients;
    }

    @GetMapping("/options")
    public Map<String, List<String>> options() {
        return clients.options();
    }

    @GetMapping
    public List<Client> list() {
        return clients.list();
    }

    @GetMapping("/{id}")
    public Client get(@PathVariable long id) {
        return clients.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Client create(@RequestBody Client client) {
        return clients.add(client);
    }

    @PutMapping("/{id}")
    public Client update(@PathVariable long id, @RequestBody Client client) {
        return clients.update(id, client);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        clients.delete(id);
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound() {
        return "Клиент не найден.";
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public String duplicate(DuplicateKeyException error) {
        return error.getMessage().contains("UNIQUE_PERSONAL_NUMBER")
                ? "Клиент с таким идентификационным номером уже существует."
                : "Клиент с таким паспортом уже существует.";
    }

    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String invalid(ConstraintViolationException error) {
        var path = error.getConstraintViolations().iterator().next().getPropertyPath().toString();
        return "Проверьте поле «" + path.substring(path.lastIndexOf('.') + 1) + "».";
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, DataIntegrityViolationException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public String badRequest() {
        return "Проверьте формат данных, даты и значения из справочников.";
    }
}
