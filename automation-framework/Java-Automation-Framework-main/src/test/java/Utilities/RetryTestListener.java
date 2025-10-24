package Utilities;

import org.testng.ITestListener;
import org.testng.ITestResult;
import org.testng.Reporter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;

/**
 * RetryTestListener handles the reporting compatibility issues with retry functionality.
 * It ensures that only the final result of retried tests is reported, not the intermediate failures.
 */
public class RetryTestListener implements ITestListener {
    
    private static final Logger logger = LoggerFactory.getLogger(RetryTestListener.class);
    
    // Thread-safe map to track retry counts for each test
    private final ConcurrentHashMap<String, Integer> retryTracker = new ConcurrentHashMap<>();

    @Override
    public void onTestStart(ITestResult result) {
        String testKey = getTestKey(result);
        retryTracker.put(testKey, retryTracker.getOrDefault(testKey, 0) + 1);
        
        int attemptNumber = retryTracker.get(testKey);
        if (attemptNumber > 1) {
            logger.info("Starting retry attempt {} for test: {}", attemptNumber, result.getMethod().getMethodName());
        }
    }

    @Override
    public void onTestSuccess(ITestResult result) {
        String testKey = getTestKey(result);
        int attemptNumber = retryTracker.getOrDefault(testKey, 1);
        
        if (attemptNumber > 1) {
            logger.info("Test {} passed on retry attempt {}", result.getMethod().getMethodName(), attemptNumber);
        }
        
        // Clean up the retry tracker
        retryTracker.remove(testKey);
    }

    @Override
    public void onTestFailure(ITestResult result) {
        String testKey = getTestKey(result);
        int attemptNumber = retryTracker.getOrDefault(testKey, 1);
        
        // Check if this test will be retried
        boolean willRetry = false;
        if (result.getMethod().getRetryAnalyzer(result) != null) {
            willRetry = result.getMethod().getRetryAnalyzer(result).retry(result);
        }
        
        if (willRetry) {
            // This is a retry attempt, mark result as skip to prevent it from appearing in final report
            result.setStatus(ITestResult.SKIP);
            logger.info("Test {} failed on attempt {} - will retry", result.getMethod().getMethodName(), attemptNumber);
        } else {
            // This is the final failure, log it properly
            logger.error("Test {} failed after {} attempt(s)", result.getMethod().getMethodName(), attemptNumber);
            retryTracker.remove(testKey);
        }
    }

    @Override
    public void onTestSkipped(ITestResult result) {
        String testKey = getTestKey(result);
        // Only log skipped tests that weren't retry attempts
        if (!retryTracker.containsKey(testKey)) {
            logger.info("Test {} was skipped", result.getMethod().getMethodName());
        }
    }

    /**
     * Generate a unique key for each test method to track retries
     */
    private String getTestKey(ITestResult result) {
        return result.getTestClass().getName() + "." + result.getMethod().getMethodName();
    }
}