package by.bank;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

@Component
class AtmModule implements AtmEnabled {}

@RestController
public class AtmController {
    // Учебные карты демо-клиента. Кредитный договор определяет банк.
    private record Card(String pin, long clientId, long contractId) {}
    private static final Map<String, Card> CARDS = Map.of(
            "4000000000000002", new Card("1234", 1, 3),
            "5555555555554444", new Card("4321", 1, 4));
    private static final Set<String> OPERATORS = Set.of("A1", "МТС", "life:)");
    private final Bank bank;

    public AtmController(Bank bank) {
        this.bank = bank;
    }

    enum Operation { AUTH, BALANCE, DEPOSIT, WITHDRAW, PAYMENT, EJECT }
    record Command(Operation operation, String card, String pin, String amount,
                   String operator, String phone) {}
    record Receipt(LocalDate day, String card, String action, BigDecimal amount, BigDecimal balance) {}

    @PostMapping("/api/atm")
    public ResponseEntity<?> execute(@RequestBody Command cmd, HttpSession session) {
        if (cmd.operation == Operation.EJECT) {
            session.invalidate();
            return ResponseEntity.noContent().build();
        }
        Card card = cmd.card == null ? null : CARDS.get(cmd.card);
        synchronized (session) {
            // Одно подтверждение PIN разрешает ровно одну операцию.
            Object authorized = session.getAttribute("card");
            session.removeAttribute("card");
            if (cmd.operation == Operation.AUTH) {
                if (card == null || !card.pin.equals(cmd.pin)) {
                    Integer attempts = (Integer) session.getAttribute("remaining");
                    int remaining = attempts == null ? 2 : attempts - 1;
                    if (remaining == 0) session.invalidate();
                    else session.setAttribute("remaining", remaining);
                    return ResponseEntity.status(401).body(Map.of("remaining", remaining,
                            "message", "Неверный номер карты или PIN-код."));
                }
                session.removeAttribute("remaining");
                session.setAttribute("card", cmd.card);
                return ResponseEntity.noContent().build();
            }
            if (card == null || !cmd.card.equals(authorized)) {
                return ResponseEntity.status(401).body(Map.of("message", "Введите PIN-код заново."));
            }
        }
        try {
            return ResponseEntity.ok(transact(cmd, card));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private Receipt transact(Command cmd, Card card) {
        String number = "**** " + cmd.card.substring(12);
        LocalDate day = bank.today();
        if (cmd.operation == Operation.BALANCE) {
            return new Receipt(day, number, "Кредитный счёт", null, bank.creditBalance(card.contractId));
        }
        if (cmd.operation == Operation.DEPOSIT) {
            return new Receipt(day, number, "Вклады клиента", null, bank.depositBalance(card.clientId));
        }
        boolean payment = cmd.operation == Operation.PAYMENT;
        if (!payment && cmd.operation != Operation.WITHDRAW) {
            throw new IllegalArgumentException("Выберите операцию.");
        }
        if (cmd.amount == null || !cmd.amount.matches(payment ? "[0-9]{1,12}([.,][0-9]{1,2})?" : "[0-9]{1,12}")) {
            throw new IllegalArgumentException("Проверьте формат суммы.");
        }
        BigDecimal amount = new BigDecimal(cmd.amount.replace(',', '.'));
        String action = "Выдача наличных";
        if (payment) {
            if (cmd.operator == null || !OPERATORS.contains(cmd.operator)
                    || cmd.phone == null || !cmd.phone.matches("[0-9]{10}") || amount.signum() == 0) {
                throw new IllegalArgumentException("Укажите оператора, 10 цифр номера и положительную сумму.");
            }
            action = "Оплата связи · " + cmd.operator + " · " + cmd.phone;
        }
        BigDecimal balance = amount.signum() == 0 ? bank.creditBalance(card.contractId)
                : bank.spend(card.contractId, amount, action, payment);
        return new Receipt(day, number, action, amount, balance);
    }
}
