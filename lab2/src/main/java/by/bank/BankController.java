package by.bank;

import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class BankController {
    private final Bank bank;
    private final JdbcTemplate db;
    private final Clients clients;

    BankController(Bank bank, JdbcTemplate db, Clients clients) {
        this.bank = bank;
        this.db = db;
        this.clients = clients;
    }

    @GetMapping("/clients")
    Clients.Person[] clients() {
        return clients.list();
    }

    @GetMapping("/bank")
    Map<String, Object> report() {
        return Map.of(
                "today", bank.today(), "atm", bank.hasAtm(),
                "currencies", db.queryForList("select * from currencies"),
                "products", db.queryForList("select * from products order by principal desc,code"),
                "contracts", db.queryForList("""
                    select c.*, a.holder, a.balance, p.title from contracts c
                    join balances a on a.number=c.principal
                    join products p on p.code=c.product order by c.id
                    """),
                "accounts", db.queryForList("select * from balances order by code,number"),
                "journal", db.queryForList("select * from journal order by day_date desc,id desc"));
    }

    @PostMapping("/contracts")
    @ResponseStatus(HttpStatus.CREATED)
    long open(@Valid @RequestBody ApplicationForm form) {
        return bank.open(form);
    }

    @PostMapping("/contracts/{id}/recall")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void recall(@PathVariable long id) {
        bank.recall(id);
    }

    @GetMapping("/contracts/{id}/schedule")
    List<Payment> schedule(@PathVariable long id) {
        return bank.schedule(id);
    }

    @PostMapping("/close-day")
    LocalDate closeDay(@RequestParam(defaultValue = "1") int days) {
        return bank.closeDays(days);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    String invalid(IllegalArgumentException ex) {
        return ex.getMessage();
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    String badForm() {
        return "Проверьте обязательные поля, формат номера, срок, сумму и ставку договора.";
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    String duplicate() {
        return "Такой номер договора уже существует.";
    }
}
