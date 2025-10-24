package Pages.Resources;

import Pages.SmartBasePage;
import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.FindBy;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HomePage extends SmartBasePage {
  private static final Logger logger = LoggerFactory.getLogger(HomePage.class);

  public HomePage(WebDriver driver) {
    super(driver, "HomePage"); // Smart context for analytics
    logger.info("HomePage initialized with Smart Retry & Self-Healing capabilities");
  }
  ///////////////////////////////////////////////////////////////////////////////////////

  private By SliderArrow = By.xpath("//div[contains(@class,'owl-next')]");

  ///////////////////////////////////////////////////////////////////////////////////////

  public void ClickSliderArrow() {
    waitForElementToBeClickable(SliderArrow);
    // wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//i[contains(@class,'fas fa-angle-right')]")));
    smartClick(SliderArrow, "Slider Arrow");
  }


  public void FindInSlider(By FindElement) {
    waitForPageToLoad();
    CheckLanguageAndChangeToArabic();
    while (true){
      waitForPageToLoad();
      if(isDisplayed(FindElement))
      {
        smartClick(FindElement, "Element in Slider");
        logger.info("Element in Slider Founded");
        break;
      }
      else
      {
        ClickSliderArrow();
        logger.info("Slider Arrow Clicked");
      }
    }
  }

  // Smart version of FindInSlider with retry and self-healing
  public void smartFindInSlider(By findElement, String elementDescription) {
    logger.info("Smart find in slider: {}", elementDescription);
    waitForPageToLoad();
    CheckLanguageAndChangeToArabic();

    int maxAttempts = 10; // Prevent infinite loop
    int attempts = 0;

    while (attempts < maxAttempts) {
      attempts++;
      waitForPageToLoad();

      // Use smart element presence checking
      if(isElementPresent(findElement, elementDescription))
      {
        smartClick(findElement, elementDescription);
        logger.info("Smart slider element found and clicked: {}", elementDescription);
        break;
      }
      else
      {
        logger.info("Element not visible, clicking slider arrow (attempt {})", attempts);
        smartClick(SliderArrow, "Slider Arrow");
        logger.info("Slider arrow clicked - attempt {}", attempts);
      }
    }

    if (attempts >= maxAttempts) {
      logger.warn("Element not found in slider after {} attempts: {}", maxAttempts, elementDescription);
    }
  }



  private By LanguageBtn = By.xpath("/html/body/app-root/main/app-navbar/nav/div[1]/div/button");


  private By ChangeLanguageToArabic = By.xpath("/html/body/app-root/main/app-navbar/nav/div[1]/div/p-menu/div/ul/li[1]/div/a");

  private By ChangeLanguageToEnglish = By.xpath("/html/body/app-root/main/app-navbar/nav/div[1]/div/p-menu/div/ul/li[2]/div/a");


  private By ArabicDashBoardText = By.xpath("//span[text() ='لوحة التحكم']");

  public void CheckLanguageAndChangeToArabic() {
    waitForPageToLoad();

    // Wait for the language button to be visible and clickable
    waitForElementToBeVisible(LanguageBtn);
    waitForElementToBeClickable(LanguageBtn);

    // Check if already in Arabic by looking for Arabic dashboard text
    try {
      if(!driver.findElement(ArabicDashBoardText).isDisplayed()){
        smartClick(LanguageBtn, "Language Button");
        waitForElementToBeClickable(ChangeLanguageToArabic);
        smartClick(ChangeLanguageToArabic, "Change Language to Arabic");
        logger.info("Language Changed to Arabic Successfully");
      }
    } catch (NoSuchElementException e) {
      // If Arabic dashboard text not found, change to Arabic
      smartClick(LanguageBtn, "Language Button");
      waitForElementToBeClickable(ChangeLanguageToArabic);
      smartClick(ChangeLanguageToArabic, "Change Language to Arabic");
      logger.info("Language Changed to Arabic Successfully");
    }
  }

}