package Utilities;

import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * RetryAnalyzer implements IRetryAnalyzer to provide retry functionality for failed tests.
 * When a test fails, it will be retried once before being marked as failed.
 * This class works in conjunction with RetryTestListener to ensure proper reporting.
 */
public class RetryAnalyzer implements IRetryAnalyzer {
    
    private static final Logger logger = LoggerFactory.getLogger(RetryAnalyzer.class);
    private int retryCount = 0;
    private static final int MAX_RETRY_COUNT = 1; // Retry once on failure
    
    @Override
    public boolean retry(ITestResult result) {
        if (retryCount < MAX_RETRY_COUNT) {
            retryCount++;
            
            // Set the test result to SKIP so it doesn't appear in the report as failed
            result.setStatus(ITestResult.SKIP);
            
            logger.info("Retrying test: {} - Attempt {} of {}", 
                result.getMethod().getMethodName(), retryCount + 1, MAX_RETRY_COUNT + 1);
            return true;
        }
        
        logger.warn("Test {} failed after {} total attempts", 
            result.getMethod().getMethodName(), MAX_RETRY_COUNT + 1);
        return false;
    }
}