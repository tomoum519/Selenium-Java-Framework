package Test;

import org.apache.commons.io.FileUtils;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;
import org.testng.annotations.Optional;
import io.cucumber.testng.AbstractTestNGCucumberTests;
import io.cucumber.testng.PickleWrapper;
import io.cucumber.testng.FeatureWrapper;
import Utilities.RetryListener;
import Utilities.CucumberRetryRunner;
import Utilities.SmartRetryAnalyzer;
import Utilities.ConfigManager;
import Utilities.WebDriverFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;


@Listeners({RetryListener.class, CucumberRetryRunner.class}) // Enable Smart Retry & Self-Healing for all tests
public class TestBase extends AbstractTestNGCucumberTests {
  private static final Logger logger = LoggerFactory.getLogger(TestBase.class);
  public static WebDriver driver;
  private static final ConfigManager config = ConfigManager.getInstance();

  @BeforeMethod
  public void InitializeDriver() {
    logger.info("🚀 Initializing WebDriver with Smart Retry & Self-Healing capabilities");

    // Print current configuration for debugging
    if (config.isDebugMode()) {
      config.printConfiguration();
    }

    try {
      // Create driver using WebDriverFactory with ConfigManager
      driver = WebDriverFactory.createDriver();

      // Print browser capabilities in debug mode
      if (config.isDebugMode()) {
        WebDriverFactory.printBrowserCapabilities(driver);
      }

      logger.info("✅ WebDriver initialization completed successfully");

    } catch (Exception e) {
      logger.error("❌ Failed to initialize WebDriver: {}", e.getMessage(), e);
      throw new RuntimeException("WebDriver initialization failed", e);
    }
  }
  

  @AfterMethod
  public void takeScreenshotOnFailure(ITestResult result) {
    if (result.getStatus() == ITestResult.FAILURE && config.shouldCaptureScreenshots()) {
      String testName = result.getName();
      String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());

      try {
        File screenshotFile = ((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE);
        String screenshotDirectory = config.getProperty("screenshot.directory", "screenshots");

        // Create directory if it doesn't exist
        File directory = new File(screenshotDirectory);
        if (!directory.exists()) {
          directory.mkdirs();
        }

        String screenshotPath = screenshotDirectory + "/" + testName + "_" + timestamp + ".png";
        FileUtils.copyFile(screenshotFile, new File(screenshotPath));

        logger.info("📸 Screenshot captured for failed test: {}", screenshotPath);

        // Add screenshot to test result for reporting
        System.setProperty("screenshot.path", screenshotPath);

      } catch (IOException e) {
        logger.error("❌ Failed to capture screenshot: {}", e.getMessage());
      }
    }

    // Clean up WebDriver
    if (driver != null) {
      try {
        driver.quit();
        logger.info("🔒 WebDriver session closed successfully");
      } catch (Exception e) {
        logger.warn("⚠️ Error closing WebDriver: {}", e.getMessage());
      }
    }
  }



  /**
   * Override runScenario method to ensure retry mechanism is applied to Cucumber scenarios
   */
  @Override
  @Test(groups = "cucumber", description = "Runs Cucumber Scenarios", dataProvider = "scenarios", retryAnalyzer = SmartRetryAnalyzer.class)
  public void runScenario(PickleWrapper pickleWrapper, FeatureWrapper featureWrapper) {
    String scenarioName = pickleWrapper.getPickle().getName();
    ConfigManager.BrowserConfig browserConfig = config.getBrowserConfig();

    logger.info("🎯 Running scenario with Smart Retry enabled: {} on {}", scenarioName, browserConfig.browser);

    try {
      super.runScenario(pickleWrapper, featureWrapper);
      logger.info("✅ Scenario completed successfully: {}", scenarioName);
    } catch (Exception e) {
      logger.error("❌ Scenario failed: {} - {}", scenarioName, e.getMessage());
      throw e;
    }
  }

}

