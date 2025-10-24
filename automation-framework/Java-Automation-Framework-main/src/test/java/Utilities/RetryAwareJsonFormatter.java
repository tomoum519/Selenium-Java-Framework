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
 * Custom JSON formatter that only writes final results to avoid showing retry attempts in reports
 */
public class RetryAwareJsonFormatter implements ConcurrentEventListener {
    
    private static final Logger logger = LoggerFactory.getLogger(RetryAwareJsonFormatter.class);
    private static final int MAX_RETRY_COUNT = 1;
    
    private final Writer out;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final Map<String, ScenarioResult> scenarioResults = new ConcurrentHashMap<>();
    private final Map<String, Integer> scenarioExecutionCount = new ConcurrentHashMap<>();
    
    public RetryAwareJsonFormatter(String filePath) throws IOException {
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
        int count = scenarioExecutionCount.getOrDefault(scenarioKey, 0) + 1;
        scenarioExecutionCount.put(scenarioKey, count);
    }
    
    private void handleTestCaseFinished(TestCaseFinished event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        int executionCount = scenarioExecutionCount.getOrDefault(scenarioKey, 1);
        Result result = event.getResult();
        
        ScenarioResult scenarioResult = new ScenarioResult();
        scenarioResult.name = event.getTestCase().getName();
        scenarioResult.status = result.getStatus().toString().toLowerCase();
        scenarioResult.duration = result.getDuration().toNanos();
        scenarioResult.executionCount = executionCount;
        
        if (result.getError() != null) {
            scenarioResult.errorMessage = result.getError().getMessage();
        }
        
        // Only store final results
        if (result.getStatus() == Status.PASSED || 
            (result.getStatus() == Status.FAILED && executionCount > MAX_RETRY_COUNT)) {
            
            scenarioResults.put(scenarioKey, scenarioResult);
            
            if (executionCount > 1) {
                logger.info("Storing final result for scenario '{}' after {} attempts: {}", 
                    event.getTestCase().getName(), executionCount, result.getStatus());
            }
        } else if (result.getStatus() == Status.FAILED && executionCount <= MAX_RETRY_COUNT) {
            logger.info("Skipping intermediate failure for scenario '{}' (attempt {} of {})", 
                event.getTestCase().getName(), executionCount, MAX_RETRY_COUNT + 1);
        }
    }
    
    private void handleTestRunFinished(TestRunFinished event) {
        try {
            // Convert final results to JSON and write to output
            List<ScenarioResult> finalResults = new ArrayList<>(scenarioResults.values());
            
            // Sort by scenario name for consistent output
            finalResults.sort(Comparator.comparing(s -> s.name));
            
            String json = gson.toJson(finalResults);
            out.write(json);
            out.flush();
            
            logger.info("Written {} final scenario results to JSON report", finalResults.size());
            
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
    
    private static class ScenarioResult {
        String name;
        String status;
        long duration;
        int executionCount;
        String errorMessage;
    }
}