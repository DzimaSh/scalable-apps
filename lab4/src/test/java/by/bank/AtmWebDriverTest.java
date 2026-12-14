package by.bank;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "bank.demo-name=Иванов Иван Иванович",
        "spring.datasource.url=jdbc:h2:mem:atmui;DATABASE_TO_LOWER=TRUE"
})
class AtmWebDriverTest {
    @LocalServerPort int port;
    @Autowired Bank bank;
    private ChromeDriver driver;
    private WebDriverWait wait;

    @AfterEach
    void close() {
        if (driver != null) driver.quit();
    }

    @Test
    void cardSessionWithCashPaymentAndReceipts() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--window-size=900,1000");
        String chrome = System.getProperty("chrome.binary");
        if (chrome != null && !chrome.isBlank()) options.setBinary(chrome);
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(8));
        driver.get("http://127.0.0.1:" + port + "/atm.html");
        // Считаем вызовы печати без открытия системного диалога.
        driver.executeScript("window.printCount = 0; window.print = () => window.printCount++");

        insert("4000 0000 0000 0002");
        for (int left = 2; left >= 0; left--) {
            pin("9999");
            text("#message", left > 0 ? "Осталось попыток — " + left : "Три ошибки");
        }
        insert("4000000000000002");
        pin("1234");
        click("[data-operation=BALANCE]");
        text("#receipt", "12 000,00 BYN");
        assertThat(driver.executeScript("return window.printCount")).isEqualTo(0L);
        click("#print");
        assertThat(driver.executeScript("return window.printCount")).isEqualTo(1L);
        click("#back");

        click("[data-operation=WITHDRAW]");
        text("#message", "повторите PIN-код");
        pin("1234");
        element("#cashAmount").sendKeys("-1");
        click("#cash button");
        element("#cashAmount:invalid").clear();
        element("#cashAmount").sendKeys("12001");
        click("#cash button");
        text("#message", "Недостаточно средств");
        assertThat(bank.creditBalance(3)).isEqualByComparingTo("12000");
        click("[data-operation=WITHDRAW]");
        pin("1234");
        element("#cashAmount").sendKeys("100");
        click("#cash button");
        text("#outcome", "Выдано 100,00 BYN");
        text("#receipt", "11 900,00 BYN");
        click("#back");

        click("[data-operation=PAYMENT]");
        pin("1234");
        new Select(element("#operator")).selectByVisibleText("A1");
        element("#phone").sendKeys("0291234567");
        element("#paymentAmount").sendKeys("5,25");
        click("#mobile button");
        text("#summary", "0291234567");
        click("#edit");
        element("#phone").clear();
        element("#phone").sendKeys("0291234568");
        click("#mobile button");
        text("#summary", "0291234568");
        assertThat(bank.creditBalance(3)).isEqualByComparingTo("11900");
        click("#pay");
        text("#receipt", "A1 · 0291234568");
        text("#receipt", "11 894,75 BYN");
        assertThat(driver.executeScript("return window.printCount")).isEqualTo(2L);
        assertThat(bank.creditBalance(3)).isEqualByComparingTo("11894.75");
        click("#back");

        click("[data-operation=DEPOSIT]");
        pin("1234");
        text("#receipt", "Вклады клиента");
        click("#eject");
        text("#message", "Карта возвращена.");
        insert("5555555555554444");
        pin("4321");
        click("[data-operation=BALANCE]");
        text("#receipt", "3 000,00 BYN");
        click("#eject");
        text("#message", "Карта возвращена.");
    }

    private WebElement element(String css) {
        return wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(css)));
    }

    private void click(String css) {
        element(css).click();
    }

    private void insert(String card) {
        element("#card").sendKeys(card);
        click("#insert button");
    }

    private void pin(String value) {
        element("#pin").sendKeys(value);
        click("#login button");
    }

    private void text(String css, String expected) {
        wait.until(d -> d.findElement(By.cssSelector(css)).getText().replace('\u00a0', ' ').contains(expected));
    }
}
