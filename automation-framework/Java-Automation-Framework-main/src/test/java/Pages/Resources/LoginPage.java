package Pages.Resources;

import Pages.SmartBasePage;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class LoginPage extends SmartBasePage {
  private static final Logger logger = LoggerFactory.getLogger(LoginPage.class);
  public static WebDriver driver;

  public LoginPage(WebDriver driver) {
    super(driver, "LoginPage"); // Smart context for analytics
    LoginPage.driver = driver;
    logger.info("LoginPage initialized with Smart Retry & Self-Healing capabilities");
  }


  private By NameField = By.xpath("/html/body/app-root/main/div/div/app-login/div/div/div[2]/div[2]/form/div/div[1]/input");

  private By PassField = By.xpath("/html/body/app-root/main/div/div/app-login/div/div/div[2]/div[2]/form/div/div[2]/input");

  private By LoginBtn = By.xpath("//button[contains(@class,'login-btn')]");

  private By LoginText = By.xpath("/html/body/app-root/main/div/div/app-login/div/div/div[2]/div[1]/div[2]/h1");

  public void EnterUserName(String username) {
    logger.info("Entering username with smart retry capabilities");
    smartSendText(NameField, username, "Username Field");
  }

  public void EnterPassword(String password) {
    logger.info("Entering password with smart retry capabilities");
    smartSendText(PassField, password, "Password Field");
  }

  public void ClickLogin() {
    logger.info("Clicking login button with smart retry and self-healing");
    smartClick(LoginBtn, "Login Button");
  }
  
  // Enhanced login method with smart capabilities
  public void smartLogin(String username, String password) {
    logger.info("Performing smart login with retry and self-healing capabilities");
    EnterUserName(username);
    EnterPassword(password);
    ClickLogin();
    logger.info("Smart login completed");
  }
  
  // Verify login page loaded with smart wait
  public boolean isLoginPageLoaded() {
    logger.info("Verifying login page loaded with smart wait strategies");
    return isElementPresent(LoginText, "Login Page Title");
  }



}
