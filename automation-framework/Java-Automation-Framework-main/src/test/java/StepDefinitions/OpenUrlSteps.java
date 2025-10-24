package StepDefinitions;

import Test.TestBase;
import io.cucumber.java.en.Given;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class OpenUrlSteps extends TestBase {
    private static final Logger logger = LoggerFactory.getLogger(OpenUrlSteps.class);

    @Given("I open the application URL")
    public void iOpenTheApplicationURL() {
        logger.info("Test: Opening application URL");
        // The URL is already opened in TestBase setup
        // Driver is already navigated to the configured URL
        logger.info("Application URL opened successfully");
    }
}
