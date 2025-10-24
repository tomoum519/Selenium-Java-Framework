package Utilities;

import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real-time Cucumber event interceptor that filters retry attempts.
 * This interceptor prevents retry attempts from being recorded in reports.
 */
public class CucumberRetryFilter implements ConcurrentEventListener {
    
    private static final Logger logger = LoggerFactory.getLogger(CucumberRetryFilter.class);
    private static final int MAX_RETRY_COUNT = 1;
    
    // Track scenario execution states
    private final ConcurrentHashMap<String, ScenarioState> scenarioStates = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TestCaseFinished> blockedEvents = new ConcurrentHashMap<>();
    
    // Event publisher to control what gets reported
    private EventPublisher eventPublisher;
    
    @Override
    public void setEventPublisher(EventPublisher publisher) {
        this.eventPublisher = publisher;
        
        // Register for all events we need to intercept
        publisher.registerHandlerFor(TestCaseStarted.class, this::handleTestCaseStarted);
        publisher.registerHandlerFor(TestCaseFinished.class, this::handleTestCaseFinished);
    }
    
    private void handleTestCaseStarted(TestCaseStarted event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        ScenarioState state = scenarioStates.computeIfAbsent(scenarioKey, k -> new ScenarioState());
        
        state.attemptCount++;
        state.testCase = event.getTestCase();
        state.currentStartEvent = event;
        
        logger.info("Test case started: {} (attempt {})", event.getTestCase().getName(), state.attemptCount);
    }
    
    private void handleTestCaseFinished(TestCaseFinished event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        ScenarioState state = scenarioStates.get(scenarioKey);
        
        if (state == null) {
            logger.warn("No state found for scenario: {}", event.getTestCase().getName());
            return;
        }
        
        Result result = event.getResult();
        Status status = result.getStatus();
        boolean isFinalResult = false;
        
        if (status == Status.PASSED) {
            // Success - always final
            isFinalResult = true;
            logger.info("Test case PASSED: {} (attempt {}) - FINAL RESULT", 
                event.getTestCase().getName(), state.attemptCount);
        } else if (status == Status.FAILED) {
            if (state.attemptCount > MAX_RETRY_COUNT) {
                // Failed after all retries - final
                isFinalResult = true;
                logger.info("Test case FAILED: {} (attempt {}) - FINAL RESULT after {} retries", 
                    event.getTestCase().getName(), state.attemptCount, MAX_RETRY_COUNT);
            } else {
                // Failed but will retry - block this event
                isFinalResult = false;
                blockedEvents.put(scenarioKey, event);
                logger.info("Test case FAILED: {} (attempt {}) - WILL RETRY, blocking from report", 
                    event.getTestCase().getName(), state.attemptCount);
            }
        } else {
            // SKIPPED, UNDEFINED, etc. - treat as final
            isFinalResult = true;
            logger.info("Test case {}: {} (attempt {}) - FINAL RESULT", 
                status, event.getTestCase().getName(), state.attemptCount);
        }
        
        if (isFinalResult) {
            state.finalResult = event;
            state.isComplete = true;
            
            // If we had blocked a previous failure, remove it
            blockedEvents.remove(scenarioKey);
            
            // Let this final event through to be reported
            logger.info("Allowing final result to be reported for: {}", event.getTestCase().getName());
        } else {
            // Block this event from being reported
            logger.info("Blocking intermediate result for: {}", event.getTestCase().getName());
            return; // Don't let this event propagate
        }
    }
    
    private String getScenarioKey(TestCase testCase) {
        URI uri = testCase.getUri();
        int line = testCase.getLocation().getLine();
        return uri.toString() + ":" + line;
    }
    
    private static class ScenarioState {
        int attemptCount = 0;
        TestCase testCase;
        TestCaseStarted currentStartEvent;
        TestCaseFinished finalResult;
        boolean isComplete = false;
    }
}