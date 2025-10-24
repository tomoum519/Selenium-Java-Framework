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
 * JSON formatter that only writes final results, filtering out retry attempts.
 */
public class FilteredJsonFormatter implements ConcurrentEventListener {
    
    private static final Logger logger = LoggerFactory.getLogger(FilteredJsonFormatter.class);
    private static final int MAX_RETRY_COUNT = 1;
    
    private final Writer out;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    
    // Track scenarios and only write final results
    private final Map<String, ScenarioTracker> scenarios = new ConcurrentHashMap<>();
    private final List<FinalResult> finalResults = new ArrayList<>();
    
    public FilteredJsonFormatter(String filePath) throws IOException {
        File file = new File(filePath);
        // Create parent directories if they don't exist
        if (file.getParentFile() != null) {
            file.getParentFile().mkdirs();
        }
        this.out = new FileWriter(file);
        logger.info("FilteredJsonFormatter initialized, will write to: {}", filePath);
    }

    @Override
    public void setEventPublisher(EventPublisher publisher) {
        publisher.registerHandlerFor(TestRunStarted.class, this::handleTestRunStarted);
        publisher.registerHandlerFor(TestCaseStarted.class, this::handleTestCaseStarted);
        publisher.registerHandlerFor(TestCaseFinished.class, this::handleTestCaseFinished);
        publisher.registerHandlerFor(TestRunFinished.class, this::handleTestRunFinished);
    }
    
    private void handleTestRunStarted(TestRunStarted event) {
        logger.info("Test run started, preparing to track scenarios for retry filtering");
    }
    
    private void handleTestCaseStarted(TestCaseStarted event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        ScenarioTracker tracker = scenarios.computeIfAbsent(scenarioKey, k -> new ScenarioTracker());
        
        tracker.name = event.getTestCase().getName();
        tracker.attemptCount++;
        tracker.startTime = System.currentTimeMillis();
        
        logger.debug("Scenario started: {} (attempt {})", tracker.name, tracker.attemptCount);
    }
    
    private void handleTestCaseFinished(TestCaseFinished event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        ScenarioTracker tracker = scenarios.get(scenarioKey);
        
        if (tracker == null) {
            logger.warn("No tracker found for scenario: {}", event.getTestCase().getName());
            return;
        }
        
        Result result = event.getResult();
        Status status = result.getStatus();
        long endTime = System.currentTimeMillis();
        long duration = endTime - tracker.startTime;
        
        // Update tracker with latest result
        tracker.latestResult = result;
        tracker.latestStatus = status;
        tracker.duration = duration;
        
        boolean shouldRecord = false;
        
        if (status == Status.PASSED) {
            // Always record passed results
            shouldRecord = true;
            logger.info("Recording PASSED result for: {} (attempt {})", tracker.name, tracker.attemptCount);
        } else if (status == Status.FAILED) {
            if (tracker.attemptCount > MAX_RETRY_COUNT) {
                // Record final failure after all retries
                shouldRecord = true;
                logger.info("Recording FAILED result for: {} (final attempt {})", tracker.name, tracker.attemptCount);
            } else {
                // Don't record - will retry
                logger.info("NOT recording FAILED result for: {} (attempt {}, will retry)", tracker.name, tracker.attemptCount);
            }
        } else {
            // Record other statuses (SKIPPED, etc.)
            shouldRecord = true;
            logger.info("Recording {} result for: {} (attempt {})", status, tracker.name, tracker.attemptCount);
        }
        
        if (shouldRecord) {
            FinalResult finalResult = new FinalResult();
            finalResult.name = tracker.name;
            finalResult.status = status.toString().toLowerCase();
            finalResult.duration = duration * 1_000_000; // Convert to nanoseconds
            finalResult.executionCount = tracker.attemptCount;
            
            if (result.getError() != null) {
                finalResult.errorMessage = result.getError().getMessage();
            }
            
            // Remove any previous result for this scenario and add the final one
            finalResults.removeIf(r -> r.name.equals(finalResult.name));
            finalResults.add(finalResult);
            
            logger.info("Added final result: {} -> {} (attempts: {})", 
                finalResult.name, finalResult.status, finalResult.executionCount);
        }
    }
    
    private void handleTestRunFinished(TestRunFinished event) {
        try {
            // Sort results by name for consistent output
            finalResults.sort(Comparator.comparing(r -> r.name));
            
            // Write only final results
            String json = gson.toJson(finalResults);
            out.write(json);
            out.flush();
            
            logger.info("Written {} final results to JSON report (filtered retry attempts)", finalResults.size());
            
            // Log statistics
            long passedCount = finalResults.stream().mapToLong(r -> "passed".equals(r.status) ? 1 : 0).sum();
            long failedCount = finalResults.stream().mapToLong(r -> "failed".equals(r.status) ? 1 : 0).sum();
            long retriedCount = finalResults.stream().mapToLong(r -> r.executionCount > 1 ? 1 : 0).sum();
            
            logger.info("Final summary: {} passed, {} failed, {} had retries", 
                passedCount, failedCount, retriedCount);
            
        } catch (IOException e) {
            logger.error("Failed to write filtered JSON report", e);
        } finally {
            try {
                out.close();
            } catch (IOException e) {
                logger.error("Failed to close JSON writer", e);
            }
        }
    }
    
    private String getScenarioKey(TestCase testCase) {
        return testCase.getUri().toString() + ":" + testCase.getLocation().getLine();
    }
    
    private static class ScenarioTracker {
        String name;
        int attemptCount = 0;
        long startTime;
        long duration;
        Result latestResult;
        Status latestStatus;
    }
    
    private static class FinalResult {
        String name;
        String status;
        long duration;
        int executionCount;
        String errorMessage;
    }
}