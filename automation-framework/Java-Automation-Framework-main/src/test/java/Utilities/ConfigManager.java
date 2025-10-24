package Utilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Configuration Manager for handling browser and environment configurations
 * Integrates with Smart Retry & Self-Healing framework
 */
public class ConfigManager {
    private static final Logger logger = LoggerFactory.getLogger(ConfigManager.class);
    private static Properties properties;
    private static ConfigManager instance;
    
    private ConfigManager() {
        loadProperties();
    }
    
    public static synchronized ConfigManager getInstance() {
        if (instance == null) {
            instance = new ConfigManager();
        }
        return instance;
    }
    
    private void loadProperties() {
        properties = new Properties();
        
        try {
            // Try to load from classpath first
            InputStream inputStream = getClass().getClassLoader().getResourceAsStream("browser.properties");
            
            if (inputStream != null) {
                properties.load(inputStream);
                logger.info("✅ Browser configuration loaded from classpath");
            } else {
                // Fallback to file system
                try (FileInputStream fileInput = new FileInputStream("src/test/resources/browser.properties")) {
                    properties.load(fileInput);
                    logger.info("✅ Browser configuration loaded from file system");
                }
            }
            
            // Override with system properties if provided
            overrideWithSystemProperties();
            
            logger.info("🔧 Configuration Manager initialized with {} properties", properties.size());
            
        } catch (IOException e) {
            logger.error("❌ Failed to load browser configuration: {}", e.getMessage());
            loadDefaultProperties();
        }
    }
    
    private void overrideWithSystemProperties() {
        // Allow system properties to override config file
        String[] systemOverrides = {
            "browser.default", "browser.headless", "environment", 
            "ci.headless.mode", "ci.browser", "parallel.enable"
        };
        
        for (String key : systemOverrides) {
            String systemValue = System.getProperty(key);
            if (systemValue != null) {
                properties.setProperty(key, systemValue);
                logger.info("🔄 Overriding {} with system property: {}", key, systemValue);
            }
        }
        
        // Special handling for Maven/command line browser parameter
        String browserParam = System.getProperty("browser");
        if (browserParam != null) {
            properties.setProperty("browser.default", browserParam);
            logger.info("🔄 Browser overridden via command line: {}", browserParam);
        }
    }
    
    private void loadDefaultProperties() {
        logger.warn("⚠️ Loading default configuration due to file loading failure");
        
        // Default configuration
        properties.setProperty("browser.default", "chrome");
        properties.setProperty("browser.headless", "false");
        properties.setProperty("environment", "staging");
        properties.setProperty("app.url.staging", "http://20.65.145.100:71/");
        properties.setProperty("retry.chrome.max.attempts", "3");
        properties.setProperty("retry.firefox.max.attempts", "4");
        properties.setProperty("retry.edge.max.attempts", "3");
        properties.setProperty("retry.safari.max.attempts", "2");
        properties.setProperty("smart.retry.enabled", "true");
        properties.setProperty("self.healing.enabled", "true");
    }
    
    // Browser Configuration Methods
    public String getDefaultBrowser() {
        return properties.getProperty("browser.default", "chrome").toLowerCase();
    }
    
    public boolean isHeadlessMode() {
        return Boolean.parseBoolean(properties.getProperty("browser.headless", "false"));
    }
    
    public boolean isCIHeadlessMode() {
        return Boolean.parseBoolean(properties.getProperty("ci.headless.mode", "true"));
    }
    
    public String getCIBrowser() {
        return properties.getProperty("ci.browser", "chrome").toLowerCase();
    }
    
    // Environment Configuration
    public String getEnvironment() {
        return properties.getProperty("environment", "staging");
    }
    
    public String getApplicationUrl() {
        String environment = getEnvironment();
        String url = properties.getProperty("app.url." + environment);
        if (url == null) {
            url = properties.getProperty("app.url.staging", "http://20.65.145.100:71/");
            logger.warn("⚠️ URL not found for environment '{}', using staging URL: {}", environment, url);
        }
        return url;
    }
    
    // Retry Configuration
    public int getMaxRetryAttempts(String browser) {
        String key = "retry." + browser.toLowerCase() + ".max.attempts";
        return Integer.parseInt(properties.getProperty(key, "3"));
    }
    
    public boolean isSmartRetryEnabled() {
        return Boolean.parseBoolean(properties.getProperty("smart.retry.enabled", "true"));
    }
    
    public boolean isSelfHealingEnabled() {
        return Boolean.parseBoolean(properties.getProperty("self.healing.enabled", "true"));
    }
    
    // Timeout Configuration
    public int getPageLoadTimeout() {
        return Integer.parseInt(properties.getProperty("browser.timeout.page.load", "60"));
    }
    
    public int getImplicitWait() {
        return Integer.parseInt(properties.getProperty("browser.timeout.implicit.wait", "5"));
    }
    
    public int getScriptTimeout() {
        return Integer.parseInt(properties.getProperty("browser.timeout.script", "30"));
    }
    
    // Performance Configuration
    public boolean shouldMaximizeWindow() {
        return Boolean.parseBoolean(properties.getProperty("browser.maximize.window", "true"));
    }
    
    public boolean shouldDeleteCookies() {
        return Boolean.parseBoolean(properties.getProperty("browser.delete.cookies", "true"));
    }
    
    public boolean shouldDisableImages(String browser) {
        String key = browser.toLowerCase() + ".disable.images";
        return Boolean.parseBoolean(properties.getProperty(key, "false"));
    }
    
    // Parallel Execution
    public boolean isParallelExecutionEnabled() {
        return Boolean.parseBoolean(properties.getProperty("parallel.enable", "true"));
    }
    
    public int getParallelBrowserCount() {
        return Integer.parseInt(properties.getProperty("parallel.browser.count", "3"));
    }
    
    // Debugging
    public boolean isDebugMode() {
        return Boolean.parseBoolean(properties.getProperty("browser.debug.mode", "false"));
    }
    
    public boolean shouldCaptureScreenshots() {
        return Boolean.parseBoolean(properties.getProperty("browser.capture.screenshots", "true"));
    }
    
    // Utility Methods
    public String getProperty(String key) {
        return properties.getProperty(key);
    }
    
    public String getProperty(String key, String defaultValue) {
        return properties.getProperty(key, defaultValue);
    }
    
    public void printConfiguration() {
        logger.info("🔧 Current Configuration:");
        logger.info("   Browser: {} (Headless: {})", getDefaultBrowser(), isHeadlessMode());
        logger.info("   Environment: {} (URL: {})", getEnvironment(), getApplicationUrl());
        logger.info("   Smart Retry: {} | Self-Healing: {}", isSmartRetryEnabled(), isSelfHealingEnabled());
        logger.info("   Parallel Execution: {} (Browsers: {})", isParallelExecutionEnabled(), getParallelBrowserCount());
        logger.info("   Timeouts - Page: {}s, Implicit: {}s, Script: {}s", 
            getPageLoadTimeout(), getImplicitWait(), getScriptTimeout());
    }
    
    /**
     * Check if running in CI environment
     */
    public boolean isCIEnvironment() {
        return System.getenv("CI") != null || 
               System.getenv("GITHUB_ACTIONS") != null || 
               System.getenv("JENKINS_URL") != null ||
               System.getProperty("ci.environment") != null;
    }
    
    /**
     * Get browser configuration optimized for current environment
     */
    public BrowserConfig getBrowserConfig() {
        boolean headless = isCIEnvironment() ? isCIHeadlessMode() : isHeadlessMode();
        String browser = isCIEnvironment() ? getCIBrowser() : getDefaultBrowser();
        
        return new BrowserConfig(browser, headless, getApplicationUrl());
    }
    
    /**
     * Browser Configuration data class
     */
    public static class BrowserConfig {
        public final String browser;
        public final boolean headless;
        public final String applicationUrl;
        
        public BrowserConfig(String browser, boolean headless, String applicationUrl) {
            this.browser = browser;
            this.headless = headless;
            this.applicationUrl = applicationUrl;
        }
        
        @Override
        public String toString() {
            return String.format("BrowserConfig{browser='%s', headless=%s, url='%s'}", 
                browser, headless, applicationUrl);
        }
    }
}