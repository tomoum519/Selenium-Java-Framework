package Pages;

import Pages.BasePage;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import Utilities.SelfHealingLocator;
import Utilities.DynamicWaitStrategy;
import java.time.Duration;

/**
 * Enhanced BasePage with smart retry, self-healing, and dynamic wait capabilities
 */
public class SmartBasePage extends BasePage {
    protected static final Logger logger = LoggerFactory.getLogger(SmartBasePage.class);

    private final SelfHealingLocator selfHealingLocator;
    private final DynamicWaitStrategy dynamicWaitStrategy;
    private final String testContext;

    // Retry tracking
    private static final int MAX_RETRY_STRATEGIES = 4;
    private int retryCount = 0;

    public SmartBasePage(WebDriver driver, String testContext) {
        super(driver);
        this.testContext = testContext;
        this.selfHealingLocator = new SelfHealingLocator(driver, testContext);
        this.dynamicWaitStrategy = new DynamicWaitStrategy(driver, testContext);
        logger.info("SmartBasePage initialized with context: {}", testContext);
    }

    public SmartBasePage(WebDriver driver) {
        this(driver, "default");
    }

    /**
     * Enhanced click with self-healing and smart retry
     */
    public void smartClick(By locator, String elementDescription) {
        logger.info("Smart click on: {} ({})", locator, elementDescription);

        // Multiple retry strategies with increasing aggression
        Exception lastException = null;

        // Strategy 1: Standard click with wait
        try {
            WebElement element = dynamicWaitStrategy.waitForElementToBeClickable(locator, elementDescription);
            scrollToElement(element);
            handlePreRetryActions();

            element.click();
            logger.info("✅ Smart click successful (standard): {}", elementDescription);
            return;

        } catch (org.openqa.selenium.ElementClickInterceptedException e) {
            logger.warn("Click intercepted, trying JavaScript click: {}", e.getMessage());
            lastException = e;

            // Strategy 2: JavaScript click for intercepted elements
            try {
                WebElement element = driver.findElement(locator);
                ((org.openqa.selenium.JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
                logger.info("✅ Smart click successful (JavaScript): {}", elementDescription);
                return;

            } catch (Exception jsException) {
                logger.warn("JavaScript click also failed: {}", jsException.getMessage());
                lastException = jsException;
            }

        } catch (org.openqa.selenium.TimeoutException e) {
            logger.warn("Element not clickable within timeout, trying with longer wait: {}", e.getMessage());
            lastException = e;

            // Strategy 3: Extended wait + JavaScript click
            try {
                waitForDynamicElements(locator); // Wait for dynamic elements to stabilize
                WebElement element = dynamicWaitStrategy.progressiveWait(locator, DynamicWaitStrategy.WaitType.CLICKABLE, 2);
                ((org.openqa.selenium.JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView(true); arguments[0].click();", element);
                logger.info("✅ Smart click successful (extended wait + JS): {}", elementDescription);
                return;

            } catch (Exception extendedException) {
                logger.warn("Extended wait strategy failed: {}", extendedException.getMessage());
                lastException = extendedException;
            }

        } catch (Exception e) {
            logger.warn("Standard click failed: {}", e.getMessage());
            lastException = e;
        }

        // Strategy 4: Self-healing locator with multiple click approaches
        logger.warn("All standard approaches failed, attempting self-healing for: {}", elementDescription);
        try {
            WebElement healedElement = selfHealingLocator.findElement(locator, elementDescription);

            // Try multiple click approaches on healed element
            Exception healingException = null;

            // 4a: Normal click on healed element
            try {
                scrollToElement(healedElement);
                healedElement.click();
                logger.info("✅ Self-healing click successful (normal): {}", elementDescription);
                return;
            } catch (Exception e) {
                healingException = e;
            }

            // 4b: JavaScript click on healed element
            try {
                ((org.openqa.selenium.JavascriptExecutor) driver).executeScript("arguments[0].click();", healedElement);
                logger.info("✅ Self-healing click successful (JavaScript): {}", elementDescription);
                return;
            } catch (Exception e) {
                healingException = e;
            }

            // 4c: Actions click on healed element
            try {
                org.openqa.selenium.interactions.Actions actions = new org.openqa.selenium.interactions.Actions(driver);
                actions.moveToElement(healedElement).click().perform();
                logger.info("✅ Self-healing click successful (Actions): {}", elementDescription);
                return;
            } catch (Exception e) {
                healingException = e;
            }

            lastException = healingException;

        } catch (Exception selfHealingException) {
            logger.warn("Self-healing locator also failed: {}", selfHealingException.getMessage());
            lastException = selfHealingException;
        }

        // All strategies failed
        logger.error("❌ All click strategies failed for: {} - Last error: {}", elementDescription,
            lastException != null ? lastException.getMessage() : "Unknown");
        throw new RuntimeException("Failed to click element after trying all strategies: " + elementDescription, lastException);
    }

    /**
     * Enhanced text input with smart retry
     */
    public void smartSendText(By locator, String text, String elementDescription) {
        logger.info("Smart send text to: {} ({})", locator, elementDescription);

        Exception lastException = null;

        // Strategy 1: Standard approach with proper wait
        try {
            WebElement element = dynamicWaitStrategy.waitForElementToBeVisible(locator, elementDescription);
            handlePreRetryActions();

            // Ensure element is actually interactable
            if (!element.isEnabled()) {
                logger.warn("Element not enabled, waiting for it to become enabled");
                waitForElementEnabled(locator);
            }

            element.clear();
            element.sendKeys(text);
            logger.info("✅ Smart text input successful (standard): {} -> {}", elementDescription, text);
            return;

        } catch (org.openqa.selenium.ElementNotInteractableException e) {
            logger.warn("Element not interactable, trying alternative approaches: {}", e.getMessage());
            lastException = e;

            // Strategy 2: JavaScript approach for non-interactable elements
            try {
                WebElement element = driver.findElement(locator);

                // Clear using JavaScript
                ((org.openqa.selenium.JavascriptExecutor) driver).executeScript("arguments[0].value = '';", element);

                // Send text using JavaScript
                ((org.openqa.selenium.JavascriptExecutor) driver).executeScript(
                    "arguments[0].value = arguments[1]; arguments[0].dispatchEvent(new Event('input', { bubbles: true }));",
                    element, text);

                logger.info("✅ Smart text input successful (JavaScript): {} -> {}", elementDescription, text);
                return;

            } catch (Exception jsException) {
                logger.warn("JavaScript approach also failed: {}", jsException.getMessage());
                lastException = jsException;
            }

        } catch (org.openqa.selenium.TimeoutException e) {
            logger.warn("Element not visible within timeout, trying with extended wait: {}", e.getMessage());
            lastException = e;

            // Strategy 3: Extended wait with Actions
            try {
                waitForDynamicElements(locator); // Wait for dynamic elements to stabilize
                WebElement element = dynamicWaitStrategy.progressiveWait(locator, DynamicWaitStrategy.WaitType.VISIBILITY, 2);

                // Scroll to element and focus
                ((org.openqa.selenium.JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView(true); arguments[0].focus();", element);
                waitForScrollCompletion(); // Wait for scroll to complete

                // Use Actions for more reliable input
                org.openqa.selenium.interactions.Actions actions = new org.openqa.selenium.interactions.Actions(driver);
                actions.moveToElement(element).click().keyDown(org.openqa.selenium.Keys.CONTROL).sendKeys("a").keyUp(org.openqa.selenium.Keys.CONTROL).sendKeys(text).perform();

                logger.info("✅ Smart text input successful (Actions): {} -> {}", elementDescription, text);
                return;

            } catch (Exception actionsException) {
                logger.warn("Actions approach failed: {}", actionsException.getMessage());
                lastException = actionsException;
            }

        } catch (Exception e) {
            logger.warn("Standard text input failed: {}", e.getMessage());
            lastException = e;
        }

        // Strategy 4: Self-healing locator with multiple input approaches
        logger.warn("All standard approaches failed, attempting self-healing for: {}", elementDescription);
        try {
            WebElement healedElement = selfHealingLocator.findElement(locator, elementDescription);

            Exception healingException = null;

            // 4a: Standard approach on healed element
            try {
                if (healedElement.isEnabled() && healedElement.isDisplayed()) {
                    healedElement.clear();
                    healedElement.sendKeys(text);
                    logger.info("✅ Self-healing text input successful (standard): {} -> {}", elementDescription, text);
                    return;
                }
            } catch (Exception e) {
                healingException = e;
            }

            // 4b: JavaScript approach on healed element
            try {
                ((org.openqa.selenium.JavascriptExecutor) driver).executeScript("arguments[0].value = arguments[1];", healedElement, text);
                logger.info("✅ Self-healing text input successful (JavaScript): {} -> {}", elementDescription, text);
                return;
            } catch (Exception e) {
                healingException = e;
            }

            // 4c: Actions approach on healed element
            try {
                org.openqa.selenium.interactions.Actions actions = new org.openqa.selenium.interactions.Actions(driver);
                actions.moveToElement(healedElement).click().sendKeys(org.openqa.selenium.Keys.CONTROL + "a").sendKeys(text).perform();
                logger.info("✅ Self-healing text input successful (Actions): {} -> {}", elementDescription, text);
                return;
            } catch (Exception e) {
                healingException = e;
            }

            lastException = healingException;

        } catch (Exception selfHealingException) {
            logger.warn("Self-healing locator also failed: {}", selfHealingException.getMessage());
            lastException = selfHealingException;
        }

        // All strategies failed
        logger.error("❌ All text input strategies failed for: {} - Last error: {}", elementDescription,
            lastException != null ? lastException.getMessage() : "Unknown");
        throw new RuntimeException("Failed to send text after trying all strategies: " + elementDescription, lastException);
    }

    /**
     * Enhanced element finding with self-healing
     */
    public WebElement smartFindElement(By locator, String elementDescription) {
        logger.debug("Smart find element: {} ({})", locator, elementDescription);

        try {
            return dynamicWaitStrategy.waitForElementToBeVisible(locator, elementDescription);

        } catch (Exception e) {
            logger.info("Standard find failed, attempting self-healing: {}", e.getMessage());
            return selfHealingLocator.findElement(locator, elementDescription);
        }
    }

    /**
     * Smart wait using best strategy for the element
     */
    public WebElement smartWait(By locator, String elementDescription) {
        return dynamicWaitStrategy.smartWait(locator, elementDescription);
    }

    /**
     * Progressive wait for retry scenarios
     */
    public WebElement progressiveWait(By locator, DynamicWaitStrategy.WaitType waitType, int attemptNumber) {
        return dynamicWaitStrategy.progressiveWait(locator, waitType, attemptNumber);
    }

    /**
     * Verify element presence with self-healing
     */
    public boolean isElementPresent(By locator, String elementDescription) {
        try {
            smartFindElement(locator, elementDescription);
            return true;
        } catch (Exception e) {
            logger.debug("Element not present: {} ({})", locator, elementDescription);
            return false;
        }
    }

    /**
     * Enhanced select dropdown with retry logic
     */
    public void smartSelectByText(By locator, String text, String elementDescription) {
        logger.info("Smart select by text: {} -> {} ({})", locator, text, elementDescription);

        try {
            WebElement element = dynamicWaitStrategy.waitForElementToBeClickable(locator, elementDescription);

            // Create Select object and select by text
            org.openqa.selenium.support.ui.Select select = new org.openqa.selenium.support.ui.Select(element);
            select.selectByVisibleText(text);

            logger.info("✅ Smart select successful: {} -> {}", elementDescription, text);

        } catch (Exception e) {
            logger.warn("Standard select failed, attempting self-healing: {}", e.getMessage());

            try {
                WebElement healedElement = selfHealingLocator.findElement(locator, elementDescription);
                org.openqa.selenium.support.ui.Select select = new org.openqa.selenium.support.ui.Select(healedElement);
                select.selectByVisibleText(text);
                logger.info("✅ Self-healing select successful: {} -> {}", elementDescription, text);

            } catch (Exception healingException) {
                logger.error("❌ Both standard and self-healing select failed for: {}", elementDescription);
                throw new RuntimeException("Failed to select even with self-healing: " + elementDescription,
                    healingException);
            }
        }
    }

    /**
     * Handle pre-retry actions based on system properties
     */
    private void handlePreRetryActions() {
        String refreshAction = System.getProperty("retry.action.refresh");
        if ("true".equals(refreshAction)) {
            logger.info("🔄 Executing page refresh as pre-retry action");
            try {
                driver.navigate().refresh();
                // Use existing page load wait from BasePage
                super.waitForPageToLoad(); // Wait for page to load completely
                System.clearProperty("retry.action.refresh"); // Clear the flag
            } catch (Exception e) {
                logger.error("Pre-retry refresh failed", e);
            }
        }
    }

    /**
     * Scroll to element with error handling
     */
    private void scrollToElement(WebElement element) {
        try {
            ((org.openqa.selenium.JavascriptExecutor) driver)
                .executeScript("arguments[0].scrollIntoView({behavior: 'smooth', block: 'center'});", element);
            waitForScrollCompletion(); // Wait for scroll to complete
        } catch (Exception e) {
            logger.debug("Scroll to element failed (non-critical): {}", e.getMessage());
        }
    }

    /**
     * Get comprehensive statistics about smart operations
     */
    public SmartPageStats getSmartPageStats() {
        SmartPageStats stats = new SmartPageStats();
        stats.healingStats = SelfHealingLocator.getHealingStats();
        stats.waitStats = DynamicWaitStrategy.getPerformanceStats();
        stats.testContext = testContext;
        return stats;
    }

    /**
     * Generate performance report for this page
     */
    public String generatePerformanceReport() {
        SmartPageStats stats = getSmartPageStats();

        StringBuilder report = new StringBuilder();
        report.append("🚀 Smart Page Performance Report\n");
        report.append("=" .repeat(50)).append("\n");
        report.append(String.format("Test Context: %s\n", stats.testContext));
        report.append("\n📊 Self-Healing Statistics:\n");
        report.append(String.format("  Cached Locators: %d\n", stats.healingStats.totalCachedLocators));
        report.append(String.format("  Healing Successes: %d\n", stats.healingStats.totalHealingSuccesses));
        report.append(String.format("  Cache Hit Rate: %.1f%%\n", stats.healingStats.cacheHitRate * 100));

        if (!stats.healingStats.successfulHealingsByContext.isEmpty()) {
            report.append("\n🏆 Healing Successes by Context:\n");
            stats.healingStats.successfulHealingsByContext.entrySet().stream()
                .sorted((e1, e2) -> e2.getValue().compareTo(e1.getValue()))
                .forEach(entry -> report.append(String.format("  %s: %d healings\n",
                    entry.getKey(), entry.getValue())));
        }

        report.append("\n⏱️ Wait Strategy Statistics:\n");
        report.append(String.format("  Wait Profiles: %d\n", stats.waitStats.totalProfiles));
        report.append(String.format("  Total Attempts: %d\n", stats.waitStats.totalAttempts));
        report.append(String.format("  Success Rate: %.1f%%\n", stats.waitStats.overallSuccessRate * 100));
        report.append(String.format("  Max Average Wait: %dms\n", stats.waitStats.longestAverageWait));

        return report.toString();
    }

    /**
     * Wait for element to stabilize (stop moving/changing)
     */
    private void waitForElementStabilization(By locator) {
        try {
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(10));
            wait.until(driver -> {
                try {
                    WebElement element = driver.findElement(locator);
                    int initialX = element.getLocation().getX();
                    int initialY = element.getLocation().getY();

                    // Brief pause to check if element is moving
                    try { Thread.sleep(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }

                    int newX = element.getLocation().getX();
                    int newY = element.getLocation().getY();

                    return initialX == newX && initialY == newY;
                } catch (Exception e) {
                    return false;
                }
            });
            logger.debug("Element stabilization check completed for: {}", locator);
        } catch (Exception e) {
            logger.warn("Element stabilization check failed: {}", e.getMessage());
        }
    }

    /**
     * Wait for element to be enabled and interactable
     */
    private void waitForElementEnabled(By locator) {
        try {
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(10));
            wait.until(ExpectedConditions.and(
                ExpectedConditions.elementToBeClickable(locator),
                driver -> {
                    try {
                        return driver.findElement(locator).isEnabled();
                    } catch (Exception e) {
                        return false;
                    }
                }
            ));
            logger.debug("Element enabled check completed for: {}", locator);
        } catch (Exception e) {
            logger.warn("Element enabled check failed: {}", e.getMessage());
        }
    }

    /**
     * Wait for scroll action to complete
     */
    private void waitForScrollCompletion() {
        try {
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(5));
            wait.until(driver -> {
                try {
                    // Wait for scroll position to stabilize
                    Long initialPosition = (Long) ((org.openqa.selenium.JavascriptExecutor) driver)
                        .executeScript("return window.pageYOffset;");

                    // Brief pause to check if scrolling continues
                    try { Thread.sleep(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }

                    Long newPosition = (Long) ((org.openqa.selenium.JavascriptExecutor) driver)
                        .executeScript("return window.pageYOffset;");

                    return initialPosition.equals(newPosition);
                } catch (Exception e) {
                    return true; // If we can't check, assume scrolling is done
                }
            });
            logger.debug("Scroll completion check finished");
        } catch (Exception e) {
            logger.warn("Scroll completion check failed: {}", e.getMessage());
        }
    }

    /**
     * Wait for dynamic elements to load and stabilize
     */
    private void waitForDynamicElements(By locator) {
        try {
            // First wait for element to be present
            dynamicWaitStrategy.waitForElementToBeVisible(locator, "Dynamic element");

            // Then wait for it to stabilize
            waitForElementStabilization(locator);

            logger.debug("Dynamic element stabilization completed for: {}", locator);
        } catch (Exception e) {
            logger.warn("Dynamic element wait failed: {}", e.getMessage());
        }
    }

    /**
     * Statistics data class
     */
    public static class SmartPageStats {
        public String testContext;
        public SelfHealingLocator.HealingStats healingStats;
        public DynamicWaitStrategy.WaitPerformanceStats waitStats;

        @Override
        public String toString() {
            return String.format("SmartPageStats{context='%s', healings=%d, waitProfiles=%d}",
                testContext,
                healingStats != null ? healingStats.totalHealingSuccesses : 0,
                waitStats != null ? waitStats.totalProfiles : 0);
        }
    }
}