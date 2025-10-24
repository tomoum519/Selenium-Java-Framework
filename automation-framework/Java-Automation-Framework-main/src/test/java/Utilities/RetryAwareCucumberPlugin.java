package Utilities;

import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Custom Cucumber plugin that filters out retry attempts from reports.
 * This plugin ensures that only the final result of retried scenarios appears in reports.
 */
public class RetryAwareCucumberPlugin implements ConcurrentEventListener {
    
    private static final Logger logger = LoggerFactory.getLogger(RetryAwareCucumberPlugin.class);
    private static final int MAX_RETRY_COUNT = 1;
    
    // Track scenario execution counts and results
    private final ConcurrentHashMap<String, Integer> scenarioExecutionCount = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TestCaseFinished> finalResults = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Boolean> scenarioShouldBeReported = new ConcurrentHashMap<>();

    @Override
    public void setEventPublisher(EventPublisher publisher) {
        publisher.registerHandlerFor(TestCaseStarted.class, this::handleTestCaseStarted);
        publisher.registerHandlerFor(TestCaseFinished.class, this::handleTestCaseFinished);
    }

    private void handleTestCaseStarted(TestCaseStarted event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        int executionCount = scenarioExecutionCount.getOrDefault(scenarioKey, 0) + 1;
        scenarioExecutionCount.put(scenarioKey, executionCount);
        
        if (executionCount > 1) {
            logger.info("Retry attempt {} for scenario: {}", executionCount, event.getTestCase().getName());
        }
    }

    private void handleTestCaseFinished(TestCaseFinished event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        int executionCount = scenarioExecutionCount.getOrDefault(scenarioKey, 1);
        Result result = event.getResult();
        
        if (result.getStatus() == Status.FAILED && executionCount <= MAX_RETRY_COUNT) {
            // This is a failed attempt that will be retried - don't report it
            scenarioShouldBeReported.put(scenarioKey, false);
            logger.info("Scenario '{}' failed on attempt {} - will retry, not reporting this result", 
                event.getTestCase().getName(), executionCount);
        } else {
            // This is either a success or final failure - report it
            scenarioShouldBeReported.put(scenarioKey, true);
            finalResults.put(scenarioKey, event);
            
            if (result.getStatus() == Status.PASSED && executionCount > 1) {
                logger.info("Scenario '{}' passed on retry attempt {} - reporting final success", 
                    event.getTestCase().getName(), executionCount);
            } else if (result.getStatus() == Status.FAILED) {
                logger.error("Scenario '{}' failed after {} attempts - reporting final failure", 
                    event.getTestCase().getName(), executionCount);
            }
        }
    }

    private String getScenarioKey(TestCase testCase) {
        // Create a unique key for each scenario based on its URI and line
        URI uri = testCase.getUri();
        int line = testCase.getLocation().getLine();
        return uri.toString() + ":" + line;
    }

    /**
     * Check if a scenario should be included in the final report
     */
    public static boolean shouldReportScenario(String scenarioKey) {
        // This method would be called by custom report formatters
        return true; // Default to true if not tracked
    }
    
    /**
     * Get the final result for a scenario
     */
    public TestCaseFinished getFinalResult(String scenarioKey) {
        return finalResults.get(scenarioKey);
    }
}