package Test;

import Utilities.ConfigManager;
import Utilities.WebDriverFactory;
import org.openqa.selenium.WebDriver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Simple test to verify ConfigManager and WebDriverFactory integration
 */
public class ConfigTest {
    private static final Logger logger = LoggerFactory.getLogger(ConfigTest.class);

    public static void main(String[] args) {
        try {
            logger.info("🧪 Starting Configuration Test");

            // Test ConfigManager
            ConfigManager config = ConfigManager.getInstance();
            logger.info("✅ ConfigManager initialized successfully");

            // Print configuration
            config.printConfiguration();

            // Test browser configuration
            ConfigManager.BrowserConfig browserConfig = config.getBrowserConfig();
            logger.info("🔧 Browser Config: {}", browserConfig);

            // Test supported browsers
            String[] supportedBrowsers = WebDriverFactory.getSupportedBrowsers();
            logger.info("🌐 Supported browsers: {}", String.join(", ", supportedBrowsers));

            // Test browser validation
            logger.info("🔍 Chrome supported: {}", WebDriverFactory.isBrowserSupported("chrome"));
            logger.info("🔍 Firefox supported: {}", WebDriverFactory.isBrowserSupported("firefox"));
            logger.info("🔍 Edge supported: {}", WebDriverFactory.isBrowserSupported("edge"));
            logger.info("🔍 Invalid browser supported: {}", WebDriverFactory.isBrowserSupported("invalid"));

            // Test WebDriver creation (quick test without full browser launch)
            logger.info("🚀 Testing WebDriver Factory setup...");

            // Test configuration properties
            logger.info("📋 Application URL: {}", config.getApplicationUrl());
            logger.info("📋 Environment: {}", config.getEnvironment());
            logger.info("📋 Headless mode: {}", config.isHeadlessMode());
            logger.info("📋 CI environment: {}", config.isCIEnvironment());
            logger.info("📋 Smart retry enabled: {}", config.isSmartRetryEnabled());

            logger.info("✅ Configuration test completed successfully!");

        } catch (Exception e) {
            logger.error("❌ Configuration test failed: {}", e.getMessage(), e);
            System.exit(1);
        }
    }
}