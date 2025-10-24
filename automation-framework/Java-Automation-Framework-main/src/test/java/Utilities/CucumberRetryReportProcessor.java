package Utilities;

import com.google.gson.*;
import org.testng.ITestListener;
import org.testng.ITestResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Post-processes Cucumber JSON reports to remove retry attempt results and show only final outcomes.
 * This listener works after test execution to clean up the generated reports.
 */
public class CucumberRetryReportProcessor implements ITestListener {
    
    private static final Logger logger = LoggerFactory.getLogger(CucumberRetryReportProcessor.class);
    private static final String JSON_REPORT_PATH = "target/cucumberReports/cucumber-TestReport.json";
    private static final String PROCESSED_REPORT_PATH = "target/cucumberReports/cucumber-TestReport-final.json";
    
    // Track scenario results across retries
    private static final ConcurrentHashMap<String, ScenarioResult> scenarioResults = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> scenarioAttempts = new ConcurrentHashMap<>();
    
    @Override
    public void onTestStart(ITestResult result) {
        String scenarioName = extractScenarioName(result);
        if (scenarioName != null) {
            int attempts = scenarioAttempts.getOrDefault(scenarioName, 0) + 1;
            scenarioAttempts.put(scenarioName, attempts);
            logger.info("Starting attempt {} for scenario: {}", attempts, scenarioName);
        }
    }
    
    @Override
    public void onTestSuccess(ITestResult result) {
        String scenarioName = extractScenarioName(result);
        if (scenarioName != null) {
            int attempts = scenarioAttempts.getOrDefault(scenarioName, 1);
            ScenarioResult scenarioResult = new ScenarioResult();
            scenarioResult.name = scenarioName;
            scenarioResult.status = "passed";
            scenarioResult.attempts = attempts;
            scenarioResult.isFinal = true;
            
            scenarioResults.put(scenarioName, scenarioResult);
            logger.info("Scenario '{}' passed on attempt {} - recording final result", scenarioName, attempts);
        }
    }
    
    @Override
    public void onTestFailure(ITestResult result) {
        String scenarioName = extractScenarioName(result);
        if (scenarioName != null) {
            int attempts = scenarioAttempts.getOrDefault(scenarioName, 1);
            
            // Check if this will be retried by looking at the retry analyzer
            boolean willRetry = false;
            if (result.getMethod().getRetryAnalyzer(result) != null) {
                try {
                    // Don't actually retry here, just check if we're at max attempts
                    willRetry = attempts <= 1; // MAX_RETRY_COUNT is 1
                } catch (Exception e) {
                    willRetry = false;
                }
            }
            
            ScenarioResult scenarioResult = new ScenarioResult();
            scenarioResult.name = scenarioName;
            scenarioResult.status = "failed";
            scenarioResult.attempts = attempts;
            scenarioResult.isFinal = !willRetry;
            scenarioResult.errorMessage = result.getThrowable() != null ? result.getThrowable().getMessage() : null;
            
            if (scenarioResult.isFinal) {
                scenarioResults.put(scenarioName, scenarioResult);
                logger.info("Scenario '{}' failed after {} attempts - recording final result", scenarioName, attempts);
            } else {
                logger.info("Scenario '{}' failed on attempt {} - will retry, not recording", scenarioName, attempts);
            }
        }
    }
    
    @Override
    public void onFinish(org.testng.ITestContext context) {
        logger.info("Test execution finished, processing Cucumber reports to remove retry attempts...");
        processJsonReport();
    }
    
    private void processJsonReport() {
        try {
            String originalPath = JSON_REPORT_PATH;
            if (!Files.exists(Paths.get(originalPath))) {
                logger.warn("Original JSON report not found at: {}", originalPath);
                return;
            }
            
            // Read the original JSON report
            String jsonContent = Files.readString(Paths.get(originalPath));
            
            if (jsonContent.trim().isEmpty()) {
                logger.warn("JSON report is empty, creating final results from tracked scenarios");
                createFinalReportFromTrackedResults();
                return;
            }
            
            // Parse and process the JSON
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            JsonElement jsonElement = JsonParser.parseString(jsonContent);
            
            if (jsonElement.isJsonArray()) {
                JsonArray originalArray = jsonElement.getAsJsonArray();
                JsonArray finalArray = new JsonArray();
                
                // Process each scenario in the report
                for (JsonElement element : originalArray) {
                    if (element.isJsonObject()) {
                        JsonObject scenario = element.getAsJsonObject();
                        String scenarioName = scenario.get("name").getAsString();
                        
                        // Check if we have tracked this scenario
                        ScenarioResult trackedResult = scenarioResults.get(scenarioName);
                        if (trackedResult != null && trackedResult.isFinal) {
                            // Use our tracked final result
                            JsonObject finalScenario = new JsonObject();
                            finalScenario.addProperty("name", trackedResult.name);
                            finalScenario.addProperty("status", trackedResult.status);
                            finalScenario.addProperty("executionCount", trackedResult.attempts);
                            
                            // Preserve duration if available
                            if (scenario.has("duration")) {
                                finalScenario.add("duration", scenario.get("duration"));
                            }
                            
                            // Add error message if available
                            if (trackedResult.errorMessage != null) {
                                finalScenario.addProperty("errorMessage", trackedResult.errorMessage);
                            }
                            
                            finalArray.add(finalScenario);
                            logger.debug("Added final result for scenario: {} (status: {}, attempts: {})", 
                                trackedResult.name, trackedResult.status, trackedResult.attempts);
                        } else {
                            // No tracked result or not final, include original (might be a scenario that didn't need retry)
                            finalArray.add(scenario);
                        }
                    }
                }
                
                // Write the processed report
                String finalJson = gson.toJson(finalArray);
                Files.writeString(Paths.get(originalPath), finalJson);
                
                logger.info("Successfully processed Cucumber JSON report. Final results contain {} scenarios", finalArray.size());
                
                long retriedScenarios = scenarioResults.values().stream()
                    .mapToLong(r -> r.attempts > 1 ? 1 : 0)
                    .sum();
                
                if (retriedScenarios > 0) {
                    logger.info("Removed retry attempts for {} scenarios, showing only final results", retriedScenarios);
                }
            }
            
        } catch (Exception e) {
            logger.error("Failed to process Cucumber JSON report", e);
        }
    }
    
    private void createFinalReportFromTrackedResults() {
        try {
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            JsonArray finalArray = new JsonArray();
            
            for (ScenarioResult result : scenarioResults.values()) {
                if (result.isFinal) {
                    JsonObject scenario = new JsonObject();
                    scenario.addProperty("name", result.name);
                    scenario.addProperty("status", result.status);
                    scenario.addProperty("executionCount", result.attempts);
                    
                    if (result.errorMessage != null) {
                        scenario.addProperty("errorMessage", result.errorMessage);
                    }
                    
                    finalArray.add(scenario);
                }
            }
            
            String finalJson = gson.toJson(finalArray);
            Files.writeString(Paths.get(JSON_REPORT_PATH), finalJson);
            
            logger.info("Created final JSON report with {} scenarios from tracked results", finalArray.size());
            
        } catch (Exception e) {
            logger.error("Failed to create final report from tracked results", e);
        }
    }
    
    private String extractScenarioName(ITestResult result) {
        try {
            // Try to extract scenario name from TestNG result
            String methodName = result.getMethod().getMethodName();
            Object[] parameters = result.getParameters();
            
            if (parameters != null && parameters.length > 0) {
                // First parameter is usually the scenario name in Cucumber-TestNG integration
                return parameters[0].toString();
            }
            
            return methodName;
        } catch (Exception e) {
            logger.warn("Could not extract scenario name from test result", e);
            return null;
        }
    }
    
    private static class ScenarioResult {
        String name;
        String status;
        int attempts;
        boolean isFinal;
        String errorMessage;
    }
}