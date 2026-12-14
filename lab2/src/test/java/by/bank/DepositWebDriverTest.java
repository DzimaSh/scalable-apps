package by.bank;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:depositui;DATABASE_TO_LOWER=TRUE")
class DepositWebDriverTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;

    // Только справочник клиентов подменён. Договор, проводки и отчёт создаёт сам банк.
    @TestConfiguration
    static class TestClients {
        @Bean @Primary
        Clients directory() {
            return new Clients("http://localhost") {
                final Person user = new Person(1, "Иванов", "Иван", "Иванович");
                @Override Person[] list() { return new Person[]{user}; }
                @Override String name(long id) { return user.name(); }
            };
        }
    }

    @Test
    void createsAndRecallsDepositAndChecksJournal() {
        var options = new ChromeOptions().addArguments("--headless=new", "--window-size=1440,1200");
        if (System.getProperty("chrome.binary") != null) options.setBinary(System.getProperty("chrome.binary"));
        var browser = new ChromeDriver(options);
        try {
            var wait = new WebDriverWait(browser, Duration.ofSeconds(8));
            browser.get("http://localhost:" + port);
            wait.until(numberOfElementsToBe(By.cssSelector("#list tbody tr"), 2));
            for (int attempt = 0; attempt < 2; attempt++) {
                browser.findElement(By.id("new")).click();
                var product = wait.until(visibilityOfElementLocated(By.name("product")));
                new Select(product).selectByValue("DEMAND");
                browser.findElement(By.name("number")).sendKeys("Д-007");
                var amount = browser.findElement(By.name("amount"));
                amount.sendKeys("-5");
                browser.findElement(By.cssSelector("#editor button")).click();
                assertThat(amount.getDomProperty("validationMessage")).isNotBlank();
                amount.clear();
                amount.sendKeys("1500");
                browser.findElement(By.cssSelector("#editor button")).click();
                if (attempt == 0) wait.until(numberOfElementsToBe(By.cssSelector("#list tbody tr"), 3));
                else wait.until(textToBePresentInElementLocated(By.id("status"), "уже существует"));
            }
            assertThat(db.queryForObject("select count(*) from accounts", Integer.class)).isEqualTo(9);
            browser.findElement(By.id("cancel")).click();
            browser.findElement(By.cssSelector("#close button")).click();
            wait.until(textToBePresentInElementLocated(By.id("status"), "пересчитаны"));
            browser.findElement(By.cssSelector("#list tbody tr:last-child button")).click();
            wait.until(alertIsPresent()).accept();
            wait.until(textToBePresentInElementLocated(By.id("list"), "Закрыт"));
            browser.findElement(By.cssSelector("[data-tab=accounts]")).click();
            assertThat(browser.findElement(By.id("totals")).getText()).contains("Обороты равны");
            browser.findElement(By.cssSelector("[data-tab=journal]")).click();
            assertThat(browser.findElement(By.id("entries")).getText()).contains("Возврат вклада · Д-007");
        } finally {
            browser.quit();
        }
    }
}
