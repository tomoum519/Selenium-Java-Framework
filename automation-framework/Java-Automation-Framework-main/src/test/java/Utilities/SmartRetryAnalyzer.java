package Utilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Intelligent retry analyzer that adapts retry strategies based on error patterns,
 * historical data, and contextual information
 */
public class SmartRetryAnalyzer implements IRetryAnalyzer {
    private static final Logger logger = LoggerFactory.getLogger(SmartRetryAnalyzer.class);

    // Global retry tracking across all test methods
    private static final Map<String, RetryContext> retryContexts = new ConcurrentHashMap<>();
    private static final RetryBudgetManager budgetManager = new RetryBudgetManager();
    private static final HistoricalRetryAnalyzer historicalAnalyzer = new HistoricalRetryAnalyzer();
    private static final ConfigManager config = ConfigManager.getInstance();

    // Configuration (fallback values if config is not available)
    private static final int DEFAULT_MAX_RETRIES = 2;
    private static final int TIMEOUT_MAX_RETRIES = 3;
    private static final int ELEMENT_NOT_FOUND_MAX_RETRIES = 4;
    private static final int STALE_ELEMENT_MAX_RETRIES = 5;
    
    // Error pattern matching
    private static final Pattern TIMEOUT_PATTERN = Pattern.compile(
        "(?i).*(timeout|waiting for|timed out|time out).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern ELEMENT_NOT_FOUND_PATTERN = Pattern.compile(
        "(?i).*(no such element|unable to locate|element not found).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern STALE_ELEMENT_PATTERN = Pattern.compile(
        "(?i).*(stale element|element is no longer attached).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern NETWORK_PATTERN = Pattern.compile(
        "(?i).*(connection|network|socket|refused).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern INTERACTABLE_PATTERN = Pattern.compile(
        "(?i).*(not interactable|not clickable|obscured|overlapped).*", Pattern.CASE_INSENSITIVE);
    private static final Pattern INVALID_SELECTOR_PATTERN = Pattern.compile(
        "(?i).*(invalid selector|invalid xpath|syntax error|not a valid xpath).*", Pattern.CASE_INSENSITIVE);
    
    @Override
    public boolean retry(ITestResult result) {
        String testKey = getTestKey(result);
        RetryContext context = retryContexts.computeIfAbsent(testKey, k -> new RetryContext());
        
        logger.info("=== RETRY ANALYSIS START === Test: {} | Current attempt: {}", testKey, context.getCurrentAttempt());
        
        // Check if we've exceeded budget for this test suite
        if (!budgetManager.canRetry(testKey)) {
            logger.warn("Retry budget exhausted for test: {}", testKey);
            return false;
        }
        
        // Analyze the failure
        FailureAnalysis analysis = analyzeFailure(result);
        context.recordAttempt(analysis);
        
        logger.info("Analysis complete - Category: {}, Retryable: {}, Attempts so far: {}", 
            analysis.category, analysis.isRetryable, context.getCurrentAttempt());
        
        // Determine retry strategy based on failure analysis
        boolean shouldRetry = shouldRetryBasedOnAnalysis(context, analysis);

        if (shouldRetry) {
            // Apply pre-retry actions
            applyPreRetryActions(analysis, context);

            // Update budget
            budgetManager.consumeRetry(testKey);

            // Get browser-specific retry info for logging
            String currentBrowser = config.getDefaultBrowser();
            int browserMaxRetries = config.getMaxRetryAttempts(currentBrowser);

            logger.info("✅ RETRY APPROVED - Smart retry #{} for test: {} | Browser: {} | Config Max: {} | Reason: {} | Strategy: {}",
                context.getCurrentAttempt() + 1, testKey, currentBrowser, browserMaxRetries, analysis.category, analysis.retryStrategy);
            
            // Record retry decision for historical learning
            historicalAnalyzer.recordRetryDecision(testKey, analysis, true);
            
            return true;
        } else {
            logger.warn("❌ RETRY DECLINED - Not retrying test: {} | Attempts: {} | Final reason: {}", 
                testKey, context.getCurrentAttempt(), analysis.category);
            
            // Record decision for learning
            historicalAnalyzer.recordRetryDecision(testKey, analysis, false);
            
            return false;
        }
    }
    
    private String getTestKey(ITestResult result) {
        String baseKey = result.getTestClass().getName() + "." + result.getMethod().getMethodName();
        
        // For Cucumber scenarios, include the scenario name to make each retry context unique
        Object[] parameters = result.getParameters();
        if (parameters != null && parameters.length > 0) {
            // Try to get scenario name from parameters (Cucumber PickleWrapper/FeatureWrapper)
            for (Object param : parameters) {
                if (param != null) {
                    String paramStr = param.toString();
                    // Extract scenario name if it contains cucumber scenario info
                    if (paramStr.contains("Create New") || paramStr.contains("Scenario")) {
                        // Extract just the scenario name part
                        if (paramStr.contains("\"") && paramStr.indexOf("\"") != paramStr.lastIndexOf("\"")) {
                            int start = paramStr.indexOf("\"") + 1;
                            int end = paramStr.indexOf("\"", start);
                            if (end > start) {
                                String scenarioName = paramStr.substring(start, end);
                                return baseKey + "[" + scenarioName + "]";
                            }
                        }
                    }
                }
            }
        }
        
        return baseKey;
    }
    
    /**
     * Get full error message including root cause for better error categorization
     */
    private String getFullErrorMessage(Throwable throwable) {
        StringBuilder errorMessage = new StringBuilder();
        
        // Add main error message
        if (throwable.getMessage() != null) {
            errorMessage.append(throwable.getMessage());
        }
        
        // Add root cause if different
        Throwable rootCause = throwable;
        while (rootCause.getCause() != null) {
            rootCause = rootCause.getCause();
        }
        
        if (rootCause != throwable && rootCause.getMessage() != null) {
            errorMessage.append(" | Root cause: ").append(rootCause.getMessage());
        }
        
        return errorMessage.toString();
    }
    
    private FailureAnalysis analyzeFailure(ITestResult result) {
        FailureAnalysis analysis = new FailureAnalysis();
        analysis.timestamp = LocalDateTime.now();
        analysis.testKey = getTestKey(result);
        
        if (result.getThrowable() != null) {
            // Get both the main error message and root cause for better categorization
            String errorMessage = getFullErrorMessage(result.getThrowable());
            analysis.errorMessage = errorMessage;
            analysis.category = categorizeError(errorMessage);
            analysis.retryStrategy = determineRetryStrategy(analysis.category, errorMessage);
            analysis.isRetryable = isErrorRetryable(analysis.category);
            analysis.estimatedRecoveryTime = estimateRecoveryTime(analysis.category);
        } else {
            analysis.category = ErrorCategory.UNKNOWN;
            analysis.isRetryable = true;
            analysis.retryStrategy = RetryStrategy.DEFAULT;
        }
        
        return analysis;
    }
    
    private ErrorCategory categorizeError(String errorMessage) {
        if (errorMessage == null) return ErrorCategory.UNKNOWN;
        
        if (TIMEOUT_PATTERN.matcher(errorMessage).matches()) {
            return ErrorCategory.TIMEOUT;
        } else if (ELEMENT_NOT_FOUND_PATTERN.matcher(errorMessage).matches()) {
            return ErrorCategory.ELEMENT_NOT_FOUND;
        } else if (STALE_ELEMENT_PATTERN.matcher(errorMessage).matches()) {
            return ErrorCategory.STALE_ELEMENT;
        } else if (NETWORK_PATTERN.matcher(errorMessage).matches()) {
            return ErrorCategory.NETWORK_ISSUE;
        } else if (INTERACTABLE_PATTERN.matcher(errorMessage).matches()) {
            return ErrorCategory.ELEMENT_NOT_INTERACTABLE;
        } else if (INVALID_SELECTOR_PATTERN.matcher(errorMessage).matches()) {
            return ErrorCategory.INVALID_SELECTOR;
        } else if (errorMessage.toLowerCase().contains("assertion")) {
            return ErrorCategory.ASSERTION_FAILURE;
        }
        
        return ErrorCategory.OTHER;
    }
    
    private RetryStrategy determineRetryStrategy(ErrorCategory category, String errorMessage) {
        switch (category) {
            case TIMEOUT:
                if (errorMessage != null && errorMessage.contains("90 second")) {
                    return RetryStrategy.EXTENDED_WAIT;
                }
                return RetryStrategy.PROGRESSIVE_WAIT;
            case ELEMENT_NOT_FOUND:
                return RetryStrategy.ELEMENT_HEALING;
            case STALE_ELEMENT:
                return RetryStrategy.PAGE_REFRESH;
            case NETWORK_ISSUE:
                return RetryStrategy.NETWORK_RECOVERY;
            case ELEMENT_NOT_INTERACTABLE:
                return RetryStrategy.INTERACTION_HEALING;
            case INVALID_SELECTOR:
                return RetryStrategy.ELEMENT_HEALING;
            default:
                return RetryStrategy.DEFAULT;
        }
    }
    
    private boolean isErrorRetryable(ErrorCategory category) {
        switch (category) {
            case TIMEOUT:
            case ELEMENT_NOT_FOUND:
            case STALE_ELEMENT:
            case NETWORK_ISSUE:
            case ELEMENT_NOT_INTERACTABLE:
            case INVALID_SELECTOR:
                return true;
            case ASSERTION_FAILURE:
                return false; // Usually indicates test logic issues
            case OTHER:
                return true; // Make OTHER retryable to handle wrapped exceptions
            default:
                return true;
        }
    }
    
    private long estimateRecoveryTime(ErrorCategory category) {
        switch (category) {
            case TIMEOUT:
                return 5000; // 5 seconds
            case ELEMENT_NOT_FOUND:
                return 2000; // 2 seconds
            case STALE_ELEMENT:
                return 3000; // 3 seconds
            case NETWORK_ISSUE:
                return 10000; // 10 seconds
            case ELEMENT_NOT_INTERACTABLE:
                return 3000; // 3 seconds
            default:
                return 2000; // 2 seconds
        }
    }
    
    private boolean shouldRetryBasedOnAnalysis(RetryContext context, FailureAnalysis analysis) {
        // Don't retry non-retryable errors
        if (!analysis.isRetryable) {
            return false;
        }
        
        // Check category-specific retry limits
        int maxRetries = getMaxRetriesForCategory(analysis.category);
        
        if (context.getCurrentAttempt() >= maxRetries) {
            return false;
        }
        
        // Check for repeated failure patterns
        if (context.hasRepeatedFailurePattern(analysis.category, 3)) {
            logger.warn("Detected repeated failure pattern for {}: {}", 
                analysis.testKey, analysis.category);
            return false;
        }
        
        // Use historical data to make smarter decisions
        double successProbability = historicalAnalyzer.getProbabilityOfSuccess(
            analysis.testKey, analysis.category, context.getCurrentAttempt() + 1);
        
        
        logger.info("Historical success probability: {} for {}, allowing retry", 
            successProbability, analysis.testKey);
        
        return true;
    }
    
    private int getMaxRetriesForCategory(ErrorCategory category) {
        // Get current browser from configuration
        String currentBrowser = config.getDefaultBrowser();

        // Get browser-specific max retries from configuration (e.g., retry.chrome.max.attempts=3)
        int browserMaxRetries = config.getMaxRetryAttempts(currentBrowser);

        logger.debug("Browser-specific max retries for {}: {}", currentBrowser, browserMaxRetries);

        // For certain error categories, we might want to be more conservative
        switch (category) {
            case TIMEOUT:
                // Use browser-specific config but cap at a reasonable limit
                return Math.min(browserMaxRetries, TIMEOUT_MAX_RETRIES + 1);
            case ELEMENT_NOT_FOUND:
                // Element issues might need more retries
                return Math.min(browserMaxRetries, ELEMENT_NOT_FOUND_MAX_RETRIES);
            case STALE_ELEMENT:
                // Stale elements often resolve with retries
                return Math.min(browserMaxRetries, STALE_ELEMENT_MAX_RETRIES);
            case NETWORK_ISSUE:
                // Network issues use browser-specific setting
                return Math.min(browserMaxRetries, 4);
            case ELEMENT_NOT_INTERACTABLE:
                // UI interaction issues use browser-specific setting
                return Math.min(browserMaxRetries, 3);
            case INVALID_SELECTOR:
                // Selector errors - usually code issues, limit retries
                return Math.min(browserMaxRetries, 2);
            case ASSERTION_FAILURE:
                return 0; // Never retry assertions - they indicate test logic issues
            case OTHER:
                // For unknown errors, use browser configuration
                return browserMaxRetries;
            default:
                return browserMaxRetries;
        }
    }
    
    private void applyPreRetryActions(FailureAnalysis analysis, RetryContext context) {
        try {
            // Wait before retry based on strategy
            long waitTime = calculateWaitTime(analysis, context);
            if (waitTime > 0) {
                logger.info("Applying pre-retry wait: {}ms for strategy: {}", 
                    waitTime, analysis.retryStrategy);
                Thread.sleep(waitTime);
            }
            
            // Apply strategy-specific actions
            switch (analysis.retryStrategy) {
                case PAGE_REFRESH:
                    // Signal that page refresh is needed (will be handled by test base)
                    System.setProperty("retry.action.refresh", "true");
                    break;
                case NETWORK_RECOVERY:
                    // Adaptive wait for network recovery using exponential backoff
                    int networkWaitTime = Math.min(context.currentAttempt * 2000, 10000); // Max 10 seconds
                    logger.info("Applying network recovery wait: {}ms", networkWaitTime);
                    try {
                        Thread.sleep(networkWaitTime);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        logger.warn("Network recovery wait interrupted");
                    }
                    break;
                case EXTENDED_WAIT:
                    // Already handled by waitTime calculation
                    break;
                default:
                    break;
            }
            
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Pre-retry action interrupted", e);
        }
    }
    
    private long calculateWaitTime(FailureAnalysis analysis, RetryContext context) {
        long baseWait = analysis.estimatedRecoveryTime;
        
        // Progressive wait strategy
        if (analysis.retryStrategy == RetryStrategy.PROGRESSIVE_WAIT) {
            return baseWait * (context.getCurrentAttempt() + 1);
        }
        
        // Extended wait for severe timeouts
        if (analysis.retryStrategy == RetryStrategy.EXTENDED_WAIT) {
            return baseWait * 2;
        }
        
        return baseWait;
    }
    
    // Enums and inner classes
    public enum ErrorCategory {
        TIMEOUT,
        ELEMENT_NOT_FOUND,
        STALE_ELEMENT,
        NETWORK_ISSUE,
        ELEMENT_NOT_INTERACTABLE,
        INVALID_SELECTOR,
        ASSERTION_FAILURE,
        OTHER,
        UNKNOWN
    }
    
    public enum RetryStrategy {
        DEFAULT,
        PROGRESSIVE_WAIT,
        EXTENDED_WAIT,
        ELEMENT_HEALING,
        PAGE_REFRESH,
        NETWORK_RECOVERY,
        INTERACTION_HEALING
    }
    
    public static class FailureAnalysis {
        public LocalDateTime timestamp;
        public String testKey;
        public String errorMessage;
        public ErrorCategory category;
        public RetryStrategy retryStrategy;
        public boolean isRetryable;
        public long estimatedRecoveryTime;
        
        @Override
        public String toString() {
            return String.format("FailureAnalysis{category=%s, strategy=%s, retryable=%s}", 
                category, retryStrategy, isRetryable);
        }
    }
    
    public static class RetryContext {
        private int currentAttempt = 0;
        private final java.util.List<FailureAnalysis> attempts = new java.util.ArrayList<>();
        
        public void recordAttempt(FailureAnalysis analysis) {
            attempts.add(analysis);
            currentAttempt++;
        }
        
        public int getCurrentAttempt() {
            return currentAttempt;
        }
        
        public boolean hasRepeatedFailurePattern(ErrorCategory category, int threshold) {
            if (attempts.size() < threshold) return false;
            
            int recentSameCategory = 0;
            for (int i = attempts.size() - threshold; i < attempts.size(); i++) {
                if (attempts.get(i).category == category) {
                    recentSameCategory++;
                }
            }
            
            return recentSameCategory >= threshold;
        }
        
        public java.util.List<FailureAnalysis> getAttempts() {
            return new java.util.ArrayList<>(attempts);
        }
    }
    
    // Static method to get retry statistics
    public static Map<String, RetryContext> getRetryStatistics() {
        return new ConcurrentHashMap<>(retryContexts);
    }
    
    // Clean up method for test session end
    public static void cleanup() {
        retryContexts.clear();
        budgetManager.reset();
    }
    
    // Clean up individual test context when test passes
    public static void cleanupTest(String testKey) {
        retryContexts.remove(testKey);
        logger.debug("Cleaned up retry context for successful test: {}", testKey);
    }
}