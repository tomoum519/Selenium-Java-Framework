package Utilities;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Custom Cucumber formatter that filters out retry attempts and only reports final results.
 * This formatter tracks scenario executions and only writes final outcomes to reports.
 */
public class RetryAwareFormatter implements ConcurrentEventListener {
    
    private static final Logger logger = LoggerFactory.getLogger(RetryAwareFormatter.class);
    private static final int MAX_RETRY_COUNT = 1;
    
    private final Writer out;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    
    // Track scenario states across retries
    private final Map<String, ScenarioTracker> scenarioTrackers = new ConcurrentHashMap<>();
    private final Map<String, TestResult> finalResults = new ConcurrentHashMap<>();
    
    public RetryAwareFormatter(String filePath) throws IOException {
        this.out = new FileWriter(new File(filePath));
    }

    @Override
    public void setEventPublisher(EventPublisher publisher) {
        publisher.registerHandlerFor(TestRunFinished.class, this::handleTestRunFinished);
        publisher.registerHandlerFor(TestCaseStarted.class, this::handleTestCaseStarted);
        publisher.registerHandlerFor(TestCaseFinished.class, this::handleTestCaseFinished);
    }
    
    private void handleTestCaseStarted(TestCaseStarted event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        
        ScenarioTracker tracker = scenarioTrackers.computeIfAbsent(scenarioKey, k -> new ScenarioTracker());
        tracker.attemptCount++;
        tracker.scenarioName = event.getTestCase().getName();
        
        logger.info("Starting attempt {} for scenario: {}", tracker.attemptCount, tracker.scenarioName);
    }
    
    private void handleTestCaseFinished(TestCaseFinished event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        ScenarioTracker tracker = scenarioTrackers.get(scenarioKey);
        
        if (tracker == null) {
            return; // Should not happen, but be defensive
        }
        
        Result result = event.getResult();
        Status status = result.getStatus();
        
        // Always update the latest result
        tracker.latestResult = event;
        
        boolean isFinalResult = false;
        
        if (status == Status.PASSED) {
            // If passed, this is always the final result
            isFinalResult = true;
            logger.info("Scenario '{}' passed on attempt {} - final result", tracker.scenarioName, tracker.attemptCount);
        } else if (status == Status.FAILED) {
            if (tracker.attemptCount > MAX_RETRY_COUNT) {
                // Failed after all retries - final result
                isFinalResult = true;
                logger.info("Scenario '{}' failed after {} attempts - final result", tracker.scenarioName, tracker.attemptCount);
            } else {
                // Failed but will retry - not final
                logger.info("Scenario '{}' failed on attempt {} - will retry", tracker.scenarioName, tracker.attemptCount);
            }
        } else {
            // SKIPPED, UNDEFINED, etc. - treat as final
            isFinalResult = true;
        }
        
        if (isFinalResult) {
            // Store the final result
            TestResult testResult = new TestResult();
            testResult.name = tracker.scenarioName;
            testResult.status = status.toString().toLowerCase();
            testResult.duration = result.getDuration().toNanos();
            testResult.executionCount = tracker.attemptCount;
            
            if (result.getError() != null) {
                testResult.errorMessage = result.getError().getMessage();
            }
            
            finalResults.put(scenarioKey, testResult);
            logger.info("Stored final result for scenario '{}': {} after {} attempts", 
                testResult.name, testResult.status, testResult.executionCount);
        }
    }
    
    private void handleTestRunFinished(TestRunFinished event) {
        try {
            // Write only final results to JSON
            List<TestResult> results = new ArrayList<>(finalResults.values());
            
            // Sort by scenario name for consistent output
            results.sort(Comparator.comparing(r -> r.name));
            
            String json = gson.toJson(results);
            out.write(json);
            out.flush();
            
            logger.info("Written {} final scenario results to report (filtered out retry attempts)", results.size());
            
            // Log summary
            long passedCount = results.stream().mapToLong(r -> "passed".equals(r.status) ? 1 : 0).sum();
            long failedCount = results.stream().mapToLong(r -> "failed".equals(r.status) ? 1 : 0).sum();
            long retriedCount = results.stream().mapToLong(r -> r.executionCount > 1 ? 1 : 0).sum();
            
            logger.info("Final results summary: {} passed, {} failed, {} scenarios had retries", 
                passedCount, failedCount, retriedCount);
            
        } catch (IOException e) {
            logger.error("Failed to write final JSON report", e);
        } finally {
            try {
                out.close();
            } catch (IOException e) {
                logger.error("Failed to close JSON report writer", e);
            }
        }
    }
    
    private String getScenarioKey(TestCase testCase) {
        return testCase.getUri().toString() + ":" + testCase.getLocation().getLine();
    }
    
    private static class ScenarioTracker {
        String scenarioName;
        int attemptCount = 0;
        TestCaseFinished latestResult;
    }
    
    private static class TestResult {
        String name;
        String status;
        long duration;
        int executionCount;
        String errorMessage;
    }
}