package by.clients;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.*;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.datasource.url=jdbc:h2:mem:ui", "student.name=Шушкевич Дмитрий Витальевич"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClientsWebDriverTest {
    @Autowired JdbcClient db;
    @Autowired ClientService clients;
    @Autowired ObjectMapper json;
    @LocalServerPort int port;
    ChromeDriver browser;
    WebDriverWait wait;
    ObjectNode student;

    @BeforeAll
    void start() {
        var options = new ChromeOptions().addArguments("--headless=new", "--window-size=1440,1000");
        if (System.getProperty("chrome.binary") != null) options.setBinary(System.getProperty("chrome.binary"));
        browser = new ChromeDriver(options);
        wait = new WebDriverWait(browser, Duration.ofSeconds(8));
        student = json.valueToTree(clients.get(1));
        student.remove("id");
        clients.delete(1);
    }

    @BeforeEach
    void open() {
        browser.get("http://localhost:" + port);
        wait.until(numberOfElementsToBe(By.cssSelector("#rows tr"), 4));
    }

    @AfterEach
    void reset() {
        db.sql("DELETE FROM clients WHERE id > 5").update();
    }

    @AfterAll
    void stop() {
        if (browser != null) browser.quit();
    }

    private WebElement element(String selector) {
        return browser.findElement(By.cssSelector(selector));
    }

    private void fill(ObjectNode data) {
        browser.executeScript("""
                const form = document.querySelector('form');
                for (const [name, value] of Object.entries(JSON.parse(arguments[0]))) {
                    const field = form.elements[name];
                    if (field.type === 'checkbox') field.checked = value;
                    else field.value = value;
                }
                """, data.toString());
    }

    private void save(ObjectNode data) {
        element("#new").click();
        fill(data);
        element("#save").click();
        wait.until(numberOfElementsToBe(By.cssSelector("#rows tr"), 5));
        assertThat(element("#rows tr:nth-child(5)").getText()).contains("Шушкевич Дмитрий Витальевич");
    }

    private int count() {
        return db.sql("SELECT COUNT(*) FROM clients").query(Integer.class).single();
    }

    @Test
    void acceptsFullClientAndRejectsDuplicateClientPassportAndId() {
        save(student);
        assertThat(clients.list().get(4).employer()).isEqualTo("Учебный банк");
        element("#new").click();
        for (ObjectNode duplicate : new ObjectNode[]{student,
                student.deepCopy().put("lastName", "Петров").put("personalNumber", "3010101A444PB1"),
                student.deepCopy().put("lastName", "Петров").put("passportNumber", "9999999")}) {
            fill(duplicate);
            browser.executeScript("document.querySelector('#error').textContent = ''");
            element("#save").click();
            wait.until(textToBePresentInElementLocated(By.id("error"), "уже существует"));
            assertThat(count()).isEqualTo(5);
        }
    }

    @Test
    void blocksBadValuesAndMissingMandatoryFieldsBeforeSending() {
        element("#new").click();
        browser.executeScript("""
                window.sent = false;
                const original = window.fetch;
                window.fetch = (...args) => { window.sent = true; return original(...args); };
                """);
        for (String[] bad : ClientCases.INVALID) {
            fill(student.deepCopy().put(bad[0], bad[1]));
            checkRejected(bad[0]);
        }
        for (String name : ClientCases.REQUIRED) {
            fill(student);
            if (name.equals("pensioner")) {
                browser.executeScript("document.querySelector('[name=pensioner]').disabled = true");
            } else {
                fill(json.createObjectNode().put(name, ""));
            }
            checkRejected(name);
        }
    }

    private void checkRejected(String name) {
        browser.executeScript("document.querySelector('#error').textContent = ''");
        element("#save").click();
        assertThat(element("#error").getText()).as(name).contains("Проверьте поле");
        assertThat(browser.executeScript("return window.sent")).as(name).isEqualTo(false);
        assertThat(count()).as(name).isEqualTo(4);
    }

    @Test
    void acceptsRequiredFieldsThenEditsAndDeletes() {
        var required = student.deepCopy();
        required.remove(ClientCases.OPTIONAL);
        save(required);
        assertThat(clients.list().get(4).income()).isNull();
        String row = "#rows tr:nth-child(5) ";
        element(row + "button:first-child").click();
        WebElement address = element("[name=address]");
        address.clear();
        address.sendKeys("ул. Новая, 1");
        element("#save").click();
        wait.until(invisibilityOfElementLocated(By.id("editor")));
        wait.until(numberOfElementsToBe(By.cssSelector("#rows tr"), 5));
        assertThat(clients.list().get(4).address()).isEqualTo("ул. Новая, 1");
        element(row + "button:last-child").click();
        wait.until(alertIsPresent()).accept();
        wait.until(numberOfElementsToBe(By.cssSelector("#rows tr"), 4));
        assertThat(count()).isEqualTo(4);
    }
}
