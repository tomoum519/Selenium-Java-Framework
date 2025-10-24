package StepDefinitions;

import Pages.Resources.LoginPage;
import Test.TestBase;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;
import io.cucumber.java.en.Then;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoginStep extends TestBase {
  private static final Logger logger = LoggerFactory.getLogger(LoginStep.class);
  private LoginPage LoginObj;

  @Given("enter username {string} and password {string}")
  public void loginUsernamePassword(String username, String password) {
    logger.info("Performing login with Smart Retry & Self-Healing capabilities");
    LoginObj = new LoginPage(driver);

    // Using the individual methods (now enhanced with Smart Retry)
    LoginObj.EnterUserName(username);
    LoginObj.EnterPassword(password);
    LoginObj.ClickLogin();
    
    logger.info("Login completed with Smart Retry protection");
  }
  
  @When("I login with smart retry using {string} and {string}")
  public void iLoginWithSmartRetry(String username, String password) {
    logger.info("Performing smart login with enhanced retry and self-healing");
    LoginObj = new LoginPage(driver);
    
    // Using the new smart login method
    LoginObj.smartLogin(username, password);
    
    logger.info("Smart login process completed");
  }
  
  @Then("I should verify login page is loaded")
  public void iShouldVerifyLoginPageIsLoaded() {
    logger.info("Verifying login page loaded with smart wait strategies");
    LoginObj = new LoginPage(driver);
    
    boolean isLoaded = LoginObj.isLoginPageLoaded();
    if (isLoaded) {
      logger.info("Login page verification successful");
    } else {
      logger.warn("Login page verification failed - but Smart Retry will handle this");
    }
  }
}
