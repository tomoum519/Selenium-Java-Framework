package Utilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages retry budgets to prevent infinite retry loops and resource exhaustion
 */
public class RetryBudgetManager {
    private static final Logger logger = LoggerFactory.getLogger(RetryBudgetManager.class);
    
    // Configuration
    private static final int DEFAULT_SUITE_RETRY_BUDGET = 50; // Total retries allowed per test suite
    private static final int DEFAULT_TEST_RETRY_BUDGET = 5;   // Max retries per individual test
    private static final int DEFAULT_CLASS_RETRY_BUDGET = 15; // Max retries per test class
    
    // Tracking
    private final AtomicInteger totalRetriesUsed = new AtomicInteger(0);
    private final ConcurrentHashMap<String, AtomicInteger> testRetries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicInteger> classRetries = new ConcurrentHashMap<>();
    
    // Budget limits
    private final int suiteRetryBudget;
    private final int testRetryBudget;
    private final int classRetryBudget;
    
    public RetryBudgetManager() {
        this.suiteRetryBudget = getConfigValue("retry.budget.suite", DEFAULT_SUITE_RETRY_BUDGET);
        this.testRetryBudget = getConfigValue("retry.budget.test", DEFAULT_TEST_RETRY_BUDGET);
        this.classRetryBudget = getConfigValue("retry.budget.class", DEFAULT_CLASS_RETRY_BUDGET);
        
        logger.info("RetryBudgetManager initialized - Suite: {}, Test: {}, Class: {}", 
            suiteRetryBudget, testRetryBudget, classRetryBudget);
    }
    
    private int getConfigValue(String property, int defaultValue) {
        String value = System.getProperty(property);
        if (value != null) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                logger.warn("Invalid value for {}: {}, using default: {}", property, value, defaultValue);
            }
        }
        return defaultValue;
    }
    
    /**
     * Check if retry is allowed for the given test
     */
    public boolean canRetry(String testKey) {
        // Check suite-wide budget
        if (totalRetriesUsed.get() >= suiteRetryBudget) {
            logger.warn("Suite retry budget exhausted: {}/{}", totalRetriesUsed.get(), suiteRetryBudget);
            return false;
        }
        
        // Check individual test budget
        int testRetryCount = testRetries.computeIfAbsent(testKey, k -> new AtomicInteger(0)).get();
        if (testRetryCount >= testRetryBudget) {
            logger.warn("Test retry budget exhausted for {}: {}/{}", testKey, testRetryCount, testRetryBudget);
            return false;
        }
        
        // Check test class budget
        String className = extractClassName(testKey);
        int classRetryCount = classRetries.computeIfAbsent(className, k -> new AtomicInteger(0)).get();
        if (classRetryCount >= classRetryBudget) {
            logger.warn("Class retry budget exhausted for {}: {}/{}", className, classRetryCount, classRetryBudget);
            return false;
        }
        
        return true;
    }
    
    /**
     * Consume a retry from the budget
     */
    public void consumeRetry(String testKey) {
        totalRetriesUsed.incrementAndGet();
        testRetries.computeIfAbsent(testKey, k -> new AtomicInteger(0)).incrementAndGet();
        
        String className = extractClassName(testKey);
        classRetries.computeIfAbsent(className, k -> new AtomicInteger(0)).incrementAndGet();
        
        logger.debug("Retry consumed - Test: {}, Total: {}/{}, Test: {}/{}, Class: {}/{}", 
            testKey,
            totalRetriesUsed.get(), suiteRetryBudget,
            testRetries.get(testKey).get(), testRetryBudget,
            classRetries.get(className).get(), classRetryBudget);
    }
    
    /**
     * Get remaining budget for suite
     */
    public int getRemainingBudget() {
        return Math.max(0, suiteRetryBudget - totalRetriesUsed.get());
    }
    
    /**
     * Get remaining budget for specific test
     */
    public int getRemainingBudget(String testKey) {
        int used = testRetries.computeIfAbsent(testKey, k -> new AtomicInteger(0)).get();
        return Math.max(0, testRetryBudget - used);
    }
    
    /**
     * Get remaining budget for test class
     */
    public int getRemainingClassBudget(String testKey) {
        String className = extractClassName(testKey);
        int used = classRetries.computeIfAbsent(className, k -> new AtomicInteger(0)).get();
        return Math.max(0, classRetryBudget - used);
    }
    
    /**
     * Get budget utilization statistics
     */
    public BudgetStats getBudgetStats() {
        BudgetStats stats = new BudgetStats();
        stats.totalRetriesUsed = totalRetriesUsed.get();
        stats.totalBudget = suiteRetryBudget;
        stats.utilizationPercentage = (double) stats.totalRetriesUsed / stats.totalBudget * 100;
        stats.remainingBudget = getRemainingBudget();
        stats.testCount = testRetries.size();
        stats.classCount = classRetries.size();
        return stats;
    }
    
    /**
     * Check if budget is critically low (< 20% remaining)
     */
    public boolean isBudgetCritical() {
        double utilizationRate = (double) totalRetriesUsed.get() / suiteRetryBudget;
        return utilizationRate > 0.8; // 80% used = critical
    }
    
    /**
     * Get warning message if budget is running low
     */
    public String getBudgetWarning() {
        if (isBudgetCritical()) {
            int remaining = getRemainingBudget();
            return String.format("⚠️ Retry budget critical: Only %d retries remaining (%.1f%% used)", 
                remaining, ((double) totalRetriesUsed.get() / suiteRetryBudget) * 100);
        }
        return null;
    }
    
    /**
     * Reset all budgets (typically called at start of new test suite)
     */
    public void reset() {
        totalRetriesUsed.set(0);
        testRetries.clear();
        classRetries.clear();
        logger.info("Retry budgets reset");
    }
    
    /**
     * Force reset for specific test (useful for debugging)
     */
    public void resetTest(String testKey) {
        AtomicInteger testCounter = testRetries.get(testKey);
        if (testCounter != null) {
            int previousCount = testCounter.getAndSet(0);
            totalRetriesUsed.addAndGet(-previousCount);
            
            String className = extractClassName(testKey);
            AtomicInteger classCounter = classRetries.get(className);
            if (classCounter != null) {
                classCounter.addAndGet(-previousCount);
            }
            
            logger.info("Reset retry count for test: {} (was: {})", testKey, previousCount);
        }
    }
    
    /**
     * Extract class name from test key
     */
    private String extractClassName(String testKey) {
        int lastDotIndex = testKey.lastIndexOf('.');
        return lastDotIndex > 0 ? testKey.substring(0, lastDotIndex) : testKey;
    }
    
    /**
     * Generate detailed budget report
     */
    public String generateBudgetReport() {
        StringBuilder report = new StringBuilder();
        BudgetStats stats = getBudgetStats();
        
        report.append("🎯 Retry Budget Report\n");
        report.append("=" .repeat(50)).append("\n");
        report.append(String.format("Suite Budget: %d/%d (%.1f%% used)\n", 
            stats.totalRetriesUsed, stats.totalBudget, stats.utilizationPercentage));
        report.append(String.format("Remaining: %d retries\n", stats.remainingBudget));
        report.append(String.format("Tests with retries: %d\n", stats.testCount));
        report.append(String.format("Classes with retries: %d\n", stats.classCount));
        
        if (isBudgetCritical()) {
            report.append("\n⚠️ WARNING: Budget is critically low!\n");
        }
        
        // Top retry consumers
        if (!testRetries.isEmpty()) {
            report.append("\n🔝 Top Retry Consumers:\n");
            testRetries.entrySet().stream()
                .sorted((e1, e2) -> e2.getValue().get() - e1.getValue().get())
                .limit(5)
                .forEach(entry -> report.append(String.format("  %s: %d retries\n", 
                    entry.getKey(), entry.getValue().get())));
        }
        
        return report.toString();
    }
    
    /**
     * Budget statistics data class
     */
    public static class BudgetStats {
        public int totalRetriesUsed;
        public int totalBudget;
        public double utilizationPercentage;
        public int remainingBudget;
        public int testCount;
        public int classCount;
        
        @Override
        public String toString() {
            return String.format("BudgetStats{used=%d, budget=%d, utilization=%.1f%%, remaining=%d}", 
                totalRetriesUsed, totalBudget, utilizationPercentage, remainingBudget);
        }
    }
}