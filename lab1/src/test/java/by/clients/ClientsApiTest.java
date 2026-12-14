package by.clients;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:api", "student.name=Шушкевич Дмитрий Витальевич"})
@AutoConfigureMockMvc
@Transactional
class ClientsApiTest {
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient db;
    @Autowired ClientService clients;
    ObjectNode student;

    @BeforeEach
    void prepare() {
        student = json.valueToTree(clients.get(1));
        student.remove("id");
    }

    private ResultActions create(ObjectNode body) throws Exception {
        return api.perform(post("/api/clients").contentType("application/json").content(body.toString()));
    }

    @Test
    void seedAndDictionaries() throws Exception {
        api.perform(get("/api/clients")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5)).andExpect(jsonPath("$[0].lastName").value("Андреева"))
                .andExpect(jsonPath("$[4].lastName").value("Шушкевич"));
        api.perform(get("/api/clients/options")).andExpect(jsonPath("$.cities.length()").value(6));
        api.perform(get("/api/clients/1")).andExpect(jsonPath("$.firstName").value("Дмитрий"));
    }

    @Test
    void rejectsDuplicatesWhenCreatingAndEditing() throws Exception {
        create(student).andExpect(status().isConflict());
        create(student.deepCopy().put("lastName", "Петров").put("personalNumber", "3010101A444PB1"))
                .andExpect(status().isConflict());
        create(student.deepCopy().put("lastName", "Петров").put("passportNumber", "9999999"))
                .andExpect(status().isConflict());
        api.perform(put("/api/clients/2").contentType("application/json").content(student.toString()))
                .andExpect(status().isConflict());
        assertThat(clients.get(2).lastName()).isEqualTo("Андреева");
        assertThat(clients.list()).hasSize(5);
    }

    @Test
    void rejectsEachMissingFieldBadMaskDateAndDictionaryValue() throws Exception {
        clients.delete(1);
        for (String field : ClientCases.REQUIRED) {
            create(student.deepCopy().without(field)).andExpect(status().isBadRequest());
        }
        for (String[] bad : ClientCases.INVALID) {
            create(student.deepCopy().put(bad[0], bad[1])).andExpect(status().isBadRequest());
        }
        for (String field : new String[]{"city", "registrationCity", "maritalStatus", "citizenship", "disability"}) {
            create(student.deepCopy().put(field, "Неизвестно")).andExpect(status().isBadRequest());
        }
        api.perform(put("/api/clients/2").contentType("application/json")
                .content(student.deepCopy().put("lastName", "1234").toString())).andExpect(status().isBadRequest());
        assertThat(db.sql("SELECT COUNT(*) FROM clients").query(Integer.class).single()).isEqualTo(4);
        assertThat(clients.get(2).lastName()).isEqualTo("Андреева");
    }

    @Test
    void supportsOnlyRequiredFieldsAndCrud() throws Exception {
        clients.delete(1);
        student.remove(ClientCases.OPTIONAL);
        String result = create(student).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(result).get("id").asLong();
        String path = "/api/clients/" + id;
        api.perform(put(path).contentType("application/json").content(student.put("address", "ул. Новая, 1").toString()))
                .andExpect(status().isOk());
        assertThat(clients.get(id).address()).isEqualTo("ул. Новая, 1");
        api.perform(delete(path)).andExpect(status().isNoContent());
        api.perform(get(path)).andExpect(status().isNotFound());
    }
}
