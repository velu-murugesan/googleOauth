package com.example.tests;

import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import javax.mail.*;
import javax.mail.search.SubjectTerm;
import javax.mail.internet.MimeMultipart;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MFAAutomationTest {

    private static final String GMAIL_USER = "987654321muniyandi@gmail.com";
    private static final String GMAIL_APP_PASSWORD = "huabzciiablyffud";

    public static void main(String[] args) throws Exception {
        String baseUrl = "https://consumer-ua9.xtime.com/scheduling/?webKey=x5cp8enhalacartexx1#/";
        String email = "987654321muniyandi@gmail.com";
        String password = "Muni@4321";

        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--start-maximized");
        options.addArguments("--disable-infobars");
        options.setExperimentalOption("excludeSwitches", new String[]{"enable-automation"});
        options.setExperimentalOption("useAutomationExtension", false);
        options.addArguments("user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/119.0.0.0 Safari/537.36");

        WebDriver driver = new ChromeDriver(options);

        Map<String, Object> params = new HashMap<>();
        params.put("source", "Object.defineProperty(navigator, 'webdriver', { get: () => undefined })");
        ((ChromeDriver) driver).executeCdpCommand("Page.addScriptToEvaluateOnNewDocument", params);

        try {
            driver.get(baseUrl);
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(30));

            // Step 1: Click "Sign in with Google"
            wait.until(ExpectedConditions.elementToBeClickable(By.xpath("//span[text()='Sign in with Google']"))).click();
            System.out.println("✅ Clicked 'Sign in with Google'");
            Thread.sleep(2000);

            // Step 2: Switch to Google login window
            String originalWindow = driver.getWindowHandle();
            Set<String> allWindows = driver.getWindowHandles();
            String googleWindow = allWindows.stream().filter(h -> !h.equals(originalWindow)).findFirst().orElse(null);
            if (googleWindow != null) {
                driver.switchTo().window(googleWindow);
                System.out.println("Switched to Google login window");
            } else {
                wait.until(ExpectedConditions.urlContains("accounts.google.com"));
            }

            // Step 3: Enter email
            driver.findElement(By.id("identifierId")).sendKeys(email);
            clickElement(driver, wait, By.xpath("//span[@jsname='V67aGc' and text()='Next']"));
            System.out.println("✅ Next after email");

            // Step 4: Enter password
            WebElement pwd = wait.until(ExpectedConditions.visibilityOfElementLocated(By.name("Passwd")));
            ((JavascriptExecutor) driver).executeScript("arguments[0].focus();", pwd);
            Thread.sleep(500);
            pwd.sendKeys(password);
            clickElement(driver, wait, By.xpath("//span[@jsname='V67aGc' and text()='Next']"));
            System.out.println("✅ Next after password");

            // Wait for 2FA screen
            Thread.sleep(5000);

            // Step 5: Click first "Try another way"
            clickIfExists(driver, wait, By.xpath("//span[normalize-space(text())='Try another way']"));
            Thread.sleep(2000);

            // Step 6: Click second "Try another way"
            clickIfExists(driver, wait, By.xpath("//div[@class='l5PPKe' and normalize-space(text())='Try another way']"));
            Thread.sleep(3000);

            // Debug info
            System.out.println("Current URL: " + driver.getCurrentUrl());
            System.out.println("Page title: " + driver.getTitle());

            // Check for "Too many attempts"
            String bodyText = driver.findElement(By.tagName("body")).getText();
            if (bodyText.contains("Too many attempts")) {
                System.err.println("⚠️ Rate limiting – waiting 2 minutes...");
                Thread.sleep(120000);
                throw new RuntimeException("Too many attempts");
            }

            // Step 7: Find the code input field (with multiple fallbacks)
            By[] codeLocators = {
                    By.id("divPinId"),
                    By.id("idvPinId"),
                    By.name("Pin"),
                    By.xpath("//input[@type='tel']"),
                    By.xpath("//input[@aria-label='Enter code']"),
                    By.cssSelector("input[autocomplete='off'][type='tel']")
            };
            WebElement codeInput = null;
            for (By loc : codeLocators) {
                try {
                    codeInput = wait.until(ExpectedConditions.presenceOfElementLocated(loc));
                    System.out.println("✅ Found code input using: " + loc);
                    break;
                } catch (Exception e) {
                    System.out.println("Locator failed: " + loc);
                }
            }
            if (codeInput == null) {
                // Save screenshot for debugging
                try {
                    byte[] screenshot = ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES);
                    try (FileOutputStream fos = new FileOutputStream("debug_screenshot.png")) {
                        fos.write(screenshot);
                    }
                    System.out.println("Saved debug_screenshot.png");
                } catch (Exception ignored) {}
                throw new RuntimeException("Code input field not found");
            }

            wait.until(ExpectedConditions.elementToBeClickable(codeInput));
            Thread.sleep(1000);

            // Step 8: Fetch verification code from Gmail (using improved extraction)
            String verificationCode = fetchVerificationCodeFromGmailWithPolling();
            System.out.println("✅ Retrieved code: " + verificationCode);

            // Step 9: Enter code using JavaScript
            ((JavascriptExecutor) driver).executeScript("arguments[0].focus();", codeInput);
            Thread.sleep(300);
            ((JavascriptExecutor) driver).executeScript("arguments[0].value = arguments[1];", codeInput, verificationCode);
            ((JavascriptExecutor) driver).executeScript("arguments[0].dispatchEvent(new Event('input', { bubbles: true }));", codeInput);
            ((JavascriptExecutor) driver).executeScript("arguments[0].dispatchEvent(new Event('change', { bubbles: true }));", codeInput);
            System.out.println("✅ Entered code via JavaScript");

            // Step 10: Click Next/Verify
            WebElement nextButton = wait.until(ExpectedConditions.elementToBeClickable(
                    By.xpath("//button[contains(.,'Next')] | //span[text()='Next']/ancestor::button | //button[contains(.,'Verify')]")));
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", nextButton);
            System.out.println("✅ Submitted verification code");

            // Step 11: Return to Xtime
            if (googleWindow != null) {
                driver.close();
                driver.switchTo().window(originalWindow);
            }
            Thread.sleep(5000);
            System.out.println("✅ Successfully logged into Xtime!");

        } catch (Exception e) {
            System.err.println("❌ Test failed: " + e.getMessage());
            e.printStackTrace();
        } finally {
            Thread.sleep(5000);
            driver.quit();
        }
    }

    private static void clickElement(WebDriver driver, WebDriverWait wait, By locator) {
        WebElement el = wait.until(ExpectedConditions.elementToBeClickable(locator));
        ((JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView({block: 'center'});", el);
        ((JavascriptExecutor) driver).executeScript("arguments[0].click();", el);
    }

    private static void clickIfExists(WebDriver driver, WebDriverWait wait, By locator) {
        try {
            WebElement el = wait.until(ExpectedConditions.elementToBeClickable(locator));
            ((JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView({block: 'center'});", el);
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", el);
            System.out.println("✅ Clicked: " + locator);
        } catch (Exception e) {
            System.out.println("⚠️ Element not clickable: " + locator);
        }
    }

    private static String fetchVerificationCodeFromGmailWithPolling() throws Exception {
        long startTime = System.currentTimeMillis();
        long timeoutMillis = 60000;
        int attempt = 0;

        while (System.currentTimeMillis() - startTime < timeoutMillis) {
            attempt++;
            System.out.println("IMAP attempt " + attempt + " - checking for verification email...");
            Properties props = new Properties();
            props.put("mail.store.protocol", "imaps");
            props.put("mail.imaps.host", "imap.gmail.com");
            props.put("mail.imaps.port", "993");
            props.put("mail.imaps.ssl.enable", "true");

            Session session = Session.getInstance(props);
            Store store = session.getStore("imaps");
            store.connect("imap.gmail.com", GMAIL_USER, GMAIL_APP_PASSWORD);

            Folder inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_ONLY);

            Message[] messages = inbox.search(new SubjectTerm("Google Verification Code"));
            System.out.println("Found " + messages.length + " messages with subject 'Google Verification Code'");

            if (messages.length > 0) {
                Message latest = messages[messages.length - 1];
                System.out.println("Latest email subject: " + latest.getSubject());

                // Extract the email body correctly (handles multipart/HTML)
                String body = getTextFromMessage(latest);
                System.out.println("Email body (first 500 chars): " + body.substring(0, Math.min(500, body.length())));

                Pattern pattern = Pattern.compile("\\b(\\d{6})\\b");
                Matcher matcher = pattern.matcher(body);
                if (matcher.find()) {
                    String code = matcher.group(1);
                    inbox.close(false);
                    store.close();
                    return code;
                } else {
                    System.out.println("Email body did not contain a 6-digit code.");
                }
            }
            inbox.close(false);
            store.close();
            System.out.println("Waiting 5 seconds before retry...");
            Thread.sleep(5000);
        }
        throw new RuntimeException("Timeout: No verification code email received within 60 seconds.");
    }

    // Helper method to extract plain text from a Message (handles multipart)
    private static String getTextFromMessage(Message message) throws Exception {
        if (message.isMimeType("text/plain")) {
            return message.getContent().toString();
        } else if (message.isMimeType("multipart/*")) {
            Multipart multipart = (Multipart) message.getContent();
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart bodyPart = multipart.getBodyPart(i);
                if (bodyPart.isMimeType("text/plain")) {
                    result.append(bodyPart.getContent().toString());
                } else if (bodyPart.isMimeType("text/html")) {
                    String html = bodyPart.getContent().toString();
                    result.append(html.replaceAll("\\<.*?\\>", " "));
                } else if (bodyPart.isMimeType("multipart/*")) {
                    result.append(getTextFromMessage((Message) bodyPart.getContent()));
                }
            }
            return result.toString();
        }
        return "";
    }
}