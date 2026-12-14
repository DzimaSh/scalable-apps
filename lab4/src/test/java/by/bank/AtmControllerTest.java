package by.bank;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "bank.demo-name=Иванов Иван Иванович")
@AutoConfigureMockMvc
@Transactional
class AtmControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Bank bank;
    @Autowired JdbcTemplate db;
    final MockHttpSession session = new MockHttpSession();

    private ResultActions send(String operation, String... fields) throws Exception {
        Map<String, String> data = new HashMap<>();
        data.put("operation", operation);
        data.put("card", "4000000000000002");
        for (int i = 0; i < fields.length; i += 2) data.put(fields[i], fields[i + 1]);
        return mvc.perform(post("/api/atm").session(session)
                .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(data)));
    }

    private void login() throws Exception {
        send("AUTH", "pin", "1234").andExpect(status().isNoContent());
    }

    @Test
    void thirdWrongPinEndsSession() throws Exception {
        for (int left = 2; left >= 0; left--) {
            send("AUTH", "pin", "0000").andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.remaining").value(left));
        }
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void pinIsValidOnlyForOneOperationAndOneCard() throws Exception {
        send("BALANCE").andExpect(status().isUnauthorized());
        send("AUTH", "pin", "0000").andExpect(status().isUnauthorized());
        login();
        send("BALANCE", "card", "5555555555554444").andExpect(status().isUnauthorized());
        send("AUTH", "pin", "0000").andExpect(jsonPath("$.remaining").value(2));
        login();
        send("DEPOSIT").andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(bank.depositBalance(1).doubleValue()));
        send("DEPOSIT").andExpect(status().isUnauthorized());
        send("EJECT").andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void cashAndPaymentDebitOnlyLinkedCredit() throws Exception {
        login();
        send("WITHDRAW", "amount", "100").andExpect(status().isOk())
                .andExpect(jsonPath("$.card").value("**** 0002"))
                .andExpect(jsonPath("$.balance").value(11900.0));
        send("WITHDRAW", "amount", "100").andExpect(status().isUnauthorized());
        login();
        send("PAYMENT", "amount", "5,25", "operator", "A1", "phone", "0291234567")
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(5.25))
                .andExpect(jsonPath("$.action").value("Оплата связи · A1 · 0291234567"));
        login();
        send("BALANCE").andExpect(jsonPath("$.balance").value(11894.75));
        assertThat(bank.creditBalance(3)).isEqualByComparingTo("11894.75");
        assertThat(db.queryForObject("""
                select sum(j.amount) from journal j join contracts c on j.debit=c.principal
                where c.id=3 and j.credit in (?,?)
                """, java.math.BigDecimal.class, Ledger.CASH, Ledger.CORR)).isEqualByComparingTo("105.25");
        assertThat(bank.creditBalance(4)).isEqualByComparingTo("3000");
        assertThat(db.queryForObject("select count(*) from journal where description like ? and amount=5.25",
                Integer.class, "%0291234567%")).isOne();
    }

    @Test
    void invalidAmountsAndPaymentDetailsDoNotChangeBalance() throws Exception {
        for (String amount : new String[]{"-1", "0.5", "1e2", "12001"}) {
            login();
            send("WITHDRAW", "amount", amount).andExpect(status().isBadRequest());
        }
        login();
        send("WITHDRAW", "amount", "0").andExpect(status().isOk());
        login();
        send("PAYMENT", "amount", "15", "operator", "МТС", "phone", "291234567")
                .andExpect(status().isBadRequest());
        login();
        send("PAYMENT", "amount", "12000.01", "operator", "МТС", "phone", "0291234567")
                .andExpect(status().isBadRequest());
        assertThat(bank.creditBalance(3)).isEqualByComparingTo("12000");
    }

    @Test
    void unusedCardBalanceRemainsAvailableAfterLoanIsPaid() throws Exception {
        bank.closeDays(366);
        login();
        send("WITHDRAW", "amount", "100").andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(11900.0));
        assertThat(db.queryForObject("select debit from accounts where number=?",
                java.math.BigDecimal.class, Ledger.number("2400", 3))).isEqualByComparingTo("12000");
    }
}
