package Runner;



import io.cucumber.testng.CucumberOptions;
import Test.TestBase;



@CucumberOptions(features = "src/test/resources", glue = {"StepDefinitions"},
        plugin = {"pretty","html:target/cucumber-html-report",
                "Utilities.FilteredHtmlFormatter:target/cucumberReports/cucumber-pretty.html",
                "Utilities.FilteredJsonFormatter:target/cucumberReports/cucumber-TestReport.json",
                "rerun:target/cucumberReports/rerun.txt",
                "junit:target/cucumberReports/cukes.xml",
                "Utilities.CucumberRetryFilter"},monochrome = true,
        tags = "@smoke"
)

public class TestRunner extends TestBase{


}
