package by.bank;

import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"bank.demo-name=Иванов Иван Иванович",
                "spring.datasource.url=jdbc:h2:mem:creditui;DATABASE_TO_LOWER=TRUE"})
class CreditWebDriverTest {
    @LocalServerPort int port;

    @Test
    void displaysBothSchedulesAndSettlesLoans() {
        var options = new ChromeOptions().addArguments("--headless=new", "--window-size=1440,1200");
        if (System.getProperty("chrome.binary") != null) options.setBinary(System.getProperty("chrome.binary"));
        var browser = new ChromeDriver(options);
        try {
            var wait = new WebDriverWait(browser, Duration.ofSeconds(8));
            browser.get("http://localhost:" + port);
            var schedules = By.xpath("//button[text()='График']");
            wait.until(numberOfElementsToBe(schedules, 2));
            for (int i = 0; i < 2; i++) {
                browser.findElements(schedules).get(i).click();
                wait.until(visibilityOfElementLocated(By.id("schedule")));
                var rows = browser.findElements(By.cssSelector("#payments tbody tr"));
                assertThat(rows).hasSize(12);
                String first = rows.get(0).getText().replace('\u00a0', ' ');
                assertThat(first).contains(i == 0 ? "924,72 169,40 1 094,12" : "0,00 35,00 35,00");
                assertThat(rows.get(11).getText()).contains("0,00 Ожидается");
                browser.findElement(By.id("hide")).click();
            }
            var days = browser.findElement(By.id("days"));
            days.clear();
            days.sendKeys("366");
            browser.findElement(By.cssSelector("#close button")).click();
            wait.until(textToBePresentInElementLocated(By.id("status"), "пересчитаны"));
            assertThat(browser.findElements(By.xpath("//td[starts-with(.,'Закрыт')]"))).hasSize(4);
            browser.findElement(By.cssSelector("[data-tab=accounts]")).click();
            assertThat(browser.findElement(By.id("totals")).getText()).contains("Обороты равны");
        } finally {
            browser.quit();
        }
    }
}
