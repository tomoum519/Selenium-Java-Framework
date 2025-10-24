package Utilities;

import io.github.bonigarcia.wdm.WebDriverManager;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.safari.SafariDriver;
import org.openqa.selenium.safari.SafariOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * WebDriverFactory - Centralized WebDriver creation and management
 * Integrates with ConfigManager for dynamic browser selection
 * Supports Smart Retry & Self-Healing capabilities
 */
public class WebDriverFactory {
    private static final Logger logger = LoggerFactory.getLogger(WebDriverFactory.class);
    private static final ConfigManager config = ConfigManager.getInstance();

    /**
     * Creates WebDriver instance based on configuration
     * @return Configured WebDriver instance
     */
    public static WebDriver createDriver() {
        ConfigManager.BrowserConfig browserConfig = config.getBrowserConfig();
        logger.info("🚀 Creating WebDriver: {} (headless: {})", browserConfig.browser, browserConfig.headless);

        WebDriver driver = createDriverByType(browserConfig.browser, browserConfig.headless);
        configureDriver(driver);

        logger.info("✅ WebDriver initialized successfully: {}", browserConfig);
        return driver;
    }

    /**
     * Creates WebDriver instance for specific browser type
     * @param browserType Browser type (chrome, firefox, edge, safari)
     * @param headless Whether to run in headless mode
     * @return WebDriver instance
     */
    public static WebDriver createDriver(String browserType, boolean headless) {
        logger.info("🚀 Creating specific WebDriver: {} (headless: {})", browserType, headless);

        WebDriver driver = createDriverByType(browserType.toLowerCase(), headless);
        configureDriver(driver);

        return driver;
    }

    /**
     * Internal method to create driver by type
     */
    private static WebDriver createDriverByType(String browserType, boolean headless) {
        switch (browserType.toLowerCase()) {
            case "chrome":
                return createChromeDriver(headless);
            case "firefox":
                return createFirefoxDriver(headless);
            case "edge":
                return createEdgeDriver(headless);
            case "safari":
                return createSafariDriver();
            default:
                logger.warn("⚠️ Unknown browser type '{}', defaulting to Chrome", browserType);
                return createChromeDriver(headless);
        }
    }

    /**
     * Creates Chrome WebDriver with optimized options
     */
    private static WebDriver createChromeDriver(boolean headless) {
        WebDriverManager.chromedriver().setup();

        ChromeOptions options = new ChromeOptions();

        // Basic Chrome options
        if (headless) {
            options.addArguments("--headless=new");
            logger.info("🔇 Chrome running in headless mode");
        }

        // Performance optimizations
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        options.addArguments("--disable-extensions");
        options.addArguments("--disable-gpu");
        options.addArguments("--disable-background-timer-throttling");
        options.addArguments("--disable-backgrounding-occluded-windows");
        options.addArguments("--disable-renderer-backgrounding");
        options.addArguments("--disable-features=TranslateUI");
        options.addArguments("--disable-ipc-flooding-protection");

        // CI/CD optimizations
        if (config.isCIEnvironment()) {
            options.addArguments("--disable-background-networking");
            options.addArguments("--disable-default-apps");
            options.addArguments("--disable-sync");
            options.addArguments("--metrics-recording-only");
            options.addArguments("--no-first-run");
            logger.info("🏭 Applied CI/CD optimizations for Chrome");
        }

        // Browser-specific optimizations from config
        if (config.getProperty("chrome.disable.images", "false").equals("true")) {
            Map<String, Object> prefs = new HashMap<>();
            prefs.put("profile.managed_default_content_settings.images", 2);
            options.setExperimentalOption("prefs", prefs);
            logger.info("🖼️ Chrome images disabled for performance");
        }

        // SSL and certificate handling
        options.addArguments("--ignore-ssl-errors=yes");
        options.addArguments("--ignore-certificate-errors");
        options.addArguments("--allow-running-insecure-content");

        // Download configuration
        if (config.getProperty("download.directory") != null) {
            Map<String, Object> prefs = new HashMap<>();
            prefs.put("download.default_directory", config.getProperty("download.directory"));
            prefs.put("download.prompt_for_download", false);
            options.setExperimentalOption("prefs", prefs);
        }

        logger.info("🟢 Chrome WebDriver created with optimized options");
        return new ChromeDriver(options);
    }

    /**
     * Creates Firefox WebDriver with optimized options
     */
    private static WebDriver createFirefoxDriver(boolean headless) {
        WebDriverManager.firefoxdriver().setup();

        FirefoxOptions options = new FirefoxOptions();

        if (headless) {
            options.addArguments("--headless");
            logger.info("🔇 Firefox running in headless mode");
        }

        // Performance optimizations
        options.addPreference("dom.webnotifications.enabled", false);
        options.addPreference("media.volume_scale", "0.0");

        // Disable images if configured
        if (config.getProperty("firefox.disable.images", "false").equals("true")) {
            options.addPreference("permissions.default.image", 2);
            logger.info("🖼️ Firefox images disabled for performance");
        }

        // SSL handling
        options.addPreference("security.tls.insecure_fallback_hosts", "");
        options.addPreference("security.tls.unrestricted_rc4_fallback", true);

        logger.info("🟠 Firefox WebDriver created");
        return new FirefoxDriver(options);
    }

    /**
     * Creates Edge WebDriver with optimized options
     */
    private static WebDriver createEdgeDriver(boolean headless) {
        WebDriverManager.edgedriver().setup();

        EdgeOptions options = new EdgeOptions();

        if (headless) {
            options.addArguments("--headless=new");
            logger.info("🔇 Edge running in headless mode");
        }

        // Performance optimizations (similar to Chrome)
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        options.addArguments("--disable-extensions");
        options.addArguments("--disable-gpu");

        // Disable images if configured
        if (config.getProperty("edge.disable.images", "false").equals("true")) {
            Map<String, Object> prefs = new HashMap<>();
            prefs.put("profile.managed_default_content_settings.images", 2);
            options.setExperimentalOption("prefs", prefs);
            logger.info("🖼️ Edge images disabled for performance");
        }

        logger.info("🔵 Edge WebDriver created");
        return new EdgeDriver(options);
    }

    /**
     * Creates Safari WebDriver (macOS only)
     */
    private static WebDriver createSafariDriver() {
        logger.info("🍎 Creating Safari WebDriver (macOS only)");

        SafariOptions options = new SafariOptions();
        options.setAutomaticInspection(false);
        options.setAutomaticProfiling(false);

        return new SafariDriver(options);
    }

    /**
     * Configures WebDriver with common settings
     */
    private static void configureDriver(WebDriver driver) {
        // Window management
        if (config.shouldMaximizeWindow()) {
            driver.manage().window().maximize();
            logger.info("🖥️ Browser window maximized");
        }

        // Cookie management
        if (config.shouldDeleteCookies()) {
            driver.manage().deleteAllCookies();
            logger.info("🍪 All cookies cleared");
        }

        // Timeout configuration
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(config.getPageLoadTimeout()));
        driver.manage().timeouts().implicitlyWait(Duration.ofSeconds(config.getImplicitWait()));
        driver.manage().timeouts().scriptTimeout(Duration.ofSeconds(config.getScriptTimeout()));

        logger.info("⏱️ Timeouts configured - Page: {}s, Implicit: {}s, Script: {}s",
            config.getPageLoadTimeout(), config.getImplicitWait(), config.getScriptTimeout());

        // Navigate to application URL
        String appUrl = config.getApplicationUrl();
        driver.get(appUrl);
        logger.info("🌐 Navigated to application: {}", appUrl);
    }

    /**
     * Gets supported browsers list
     */
    public static String[] getSupportedBrowsers() {
        return new String[]{"chrome", "firefox", "edge", "safari"};
    }

    /**
     * Validates if browser is supported
     */
    public static boolean isBrowserSupported(String browser) {
        if (browser == null) return false;

        for (String supported : getSupportedBrowsers()) {
            if (supported.equalsIgnoreCase(browser.trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gets browser capabilities info for debugging
     */
    public static void printBrowserCapabilities(WebDriver driver) {
        try {
            org.openqa.selenium.Capabilities caps = ((org.openqa.selenium.HasCapabilities) driver).getCapabilities();
            logger.info("🔧 Browser Capabilities:");
            logger.info("   Browser: {} {}", caps.getBrowserName(), caps.getBrowserVersion());
            logger.info("   Platform: {}", caps.getPlatformName());

            if (config.isDebugMode()) {
                logger.debug("   All capabilities: {}", caps.asMap());
            }
        } catch (Exception e) {
            logger.warn("⚠️ Could not retrieve browser capabilities: {}", e.getMessage());
        }
    }
}