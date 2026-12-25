package com.internmeet.web.e2e;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;

/**
 * Başarısız olan E2E testinin hemen ardından (tarayıcı kapanmadan) ekran görüntüsü ve sayfa HTML'ini kaydeder.
 * Dosyalar CI'da {@code e2e-test-reports} artifact'ına eklenir.
 */
class ScreenshotOnFailure implements AfterTestExecutionCallback {

    @Override
    public void afterTestExecution(ExtensionContext context) throws IOException {
        WebDriver driver = E2ETestBase.driver();
        if (context.getExecutionException().isEmpty() || driver == null) {
            return;
        }
        Path dir = Path.of(System.getProperty("e2e.screenshots", "target/e2e-screenshots"));
        Files.createDirectories(dir);
        String name = context.getRequiredTestClass().getSimpleName() + "_" + context.getRequiredTestMethod().getName();

        Path png = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE).toPath();
        Files.copy(png, dir.resolve(name + ".png"), StandardCopyOption.REPLACE_EXISTING);
        String html = "<!-- " + driver.getCurrentUrl() + " -->\n" + driver.getPageSource();
        Files.writeString(dir.resolve(name + ".html"), html, StandardCharsets.UTF_8);
    }
}
