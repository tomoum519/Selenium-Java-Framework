package Utilities;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dynamic wait strategies that adapt based on historical performance data
 */
public class DynamicWaitStrategy {
    private static final Logger logger = LoggerFactory.getLogger(DynamicWaitStrategy.class);
    
    private static final Map<String, WaitProfile> waitProfiles = new ConcurrentHashMap<>();
    private static final HistoricalDataManager historicalDataManager = new HistoricalDataManager();
    
    // Default configurations
    private static final int DEFAULT_WAIT_SECONDS = 30;
    private static final int MIN_WAIT_SECONDS = 5;
    private static final int MAX_WAIT_SECONDS = 120;
    private static final int POLL_INTERVAL_MS = 500;
    
    private final WebDriver driver;
    private final String testContext;
    
    public DynamicWaitStrategy(WebDriver driver, String testContext) {
        this.driver = driver;
        this.testContext = testContext;
    }
    
    /**
     * Wait for element to be visible with dynamic timeout
     */
    public WebElement waitForElementToBeVisible(By locator) {
        return waitForElementToBeVisible(locator, null);
    }
    
    /**
     * Wait for element to be visible with dynamic timeout and context
     */
    public WebElement waitForElementToBeVisible(By locator, String elementDescription) {
        String profileKey = generateProfileKey(locator, elementDescription);
        WaitProfile profile = getOrCreateWaitProfile(profileKey);
        
        int dynamicTimeout = calculateDynamicTimeout(profile, WaitType.VISIBILITY);
        
        logger.debug("Dynamic wait for visibility: {} seconds (profile: {})", dynamicTimeout, profileKey);
        
        long startTime = System.currentTimeMillis();
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(dynamicTimeout));
        wait.pollingEvery(Duration.ofMillis(POLL_INTERVAL_MS));
        
        try {
            WebElement element = wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
            
            // Record successful wait
            long actualWaitTime = System.currentTimeMillis() - startTime;
            profile.recordSuccess(WaitType.VISIBILITY, actualWaitTime);
            updateWaitProfile(profileKey, profile);
            
            return element;
            
        } catch (Exception e) {
            // Record failed wait
            long actualWaitTime = System.currentTimeMillis() - startTime;
            profile.recordFailure(WaitType.VISIBILITY, actualWaitTime);
            updateWaitProfile(profileKey, profile);
            
            throw e;
        }
    }
    
    /**
     * Wait for element to be clickable with dynamic timeout
     */
    public WebElement waitForElementToBeClickable(By locator) {
        return waitForElementToBeClickable(locator, null);
    }
    
    /**
     * Wait for element to be clickable with dynamic timeout and context
     */
    public WebElement waitForElementToBeClickable(By locator, String elementDescription) {
        String profileKey = generateProfileKey(locator, elementDescription);
        WaitProfile profile = getOrCreateWaitProfile(profileKey);
        
        int dynamicTimeout = calculateDynamicTimeout(profile, WaitType.CLICKABLE);
        
        logger.debug("Dynamic wait for clickable: {} seconds (profile: {})", dynamicTimeout, profileKey);
        
        long startTime = System.currentTimeMillis();
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(dynamicTimeout));
        wait.pollingEvery(Duration.ofMillis(POLL_INTERVAL_MS));
        
        try {
            WebElement element = wait.until(ExpectedConditions.elementToBeClickable(locator));
            
            // Record successful wait
            long actualWaitTime = System.currentTimeMillis() - startTime;
            profile.recordSuccess(WaitType.CLICKABLE, actualWaitTime);
            updateWaitProfile(profileKey, profile);
            
            return element;
            
        } catch (Exception e) {
            // Record failed wait
            long actualWaitTime = System.currentTimeMillis() - startTime;
            profile.recordFailure(WaitType.CLICKABLE, actualWaitTime);
            updateWaitProfile(profileKey, profile);
            
            throw e;
        }
    }
    
    /**
     * Wait for element to be present with dynamic timeout
     */
    public WebElement waitForElementToBePresent(By locator) {
        return waitForElementToBePresent(locator, null);
    }
    
    /**
     * Wait for element to be present with dynamic timeout and context
     */
    public WebElement waitForElementToBePresent(By locator, String elementDescription) {
        String profileKey = generateProfileKey(locator, elementDescription);
        WaitProfile profile = getOrCreateWaitProfile(profileKey);
        
        int dynamicTimeout = calculateDynamicTimeout(profile, WaitType.PRESENCE);
        
        logger.debug("Dynamic wait for presence: {} seconds (profile: {})", dynamicTimeout, profileKey);
        
        long startTime = System.currentTimeMillis();
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(dynamicTimeout));
        wait.pollingEvery(Duration.ofMillis(POLL_INTERVAL_MS));
        
        try {
            WebElement element = wait.until(ExpectedConditions.presenceOfElementLocated(locator));
            
            // Record successful wait
            long actualWaitTime = System.currentTimeMillis() - startTime;
            profile.recordSuccess(WaitType.PRESENCE, actualWaitTime);
            updateWaitProfile(profileKey, profile);
            
            return element;
            
        } catch (Exception e) {
            // Record failed wait
            long actualWaitTime = System.currentTimeMillis() - startTime;
            profile.recordFailure(WaitType.PRESENCE, actualWaitTime);
            updateWaitProfile(profileKey, profile);
            
            throw e;
        }
    }
    
    /**
     * Progressive wait - increases timeout with each attempt
     */
    public WebElement progressiveWait(By locator, WaitType waitType, int attemptNumber) {
        String profileKey = generateProfileKey(locator, "progressive");
        WaitProfile profile = getOrCreateWaitProfile(profileKey);
        
        // Increase timeout based on attempt number
        int baseTimeout = calculateDynamicTimeout(profile, waitType);
        int progressiveTimeout = Math.min(MAX_WAIT_SECONDS, baseTimeout * attemptNumber);
        
        logger.info("Progressive wait attempt #{}: {} seconds for {}", attemptNumber, progressiveTimeout, locator);
        
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(progressiveTimeout));
        wait.pollingEvery(Duration.ofMillis(POLL_INTERVAL_MS));
        
        return executeWaitCondition(wait, locator, waitType);
    }
    
    /**
     * Smart wait that chooses best strategy based on historical data
     */
    public WebElement smartWait(By locator, String elementDescription) {
        String profileKey = generateProfileKey(locator, elementDescription);
        WaitProfile profile = getOrCreateWaitProfile(profileKey);
        
        // Analyze which wait type has best success rate for this element
        WaitType bestStrategy = profile.getBestWaitStrategy();
        
        logger.debug("Smart wait using strategy: {} for {}", bestStrategy, profileKey);
        
        switch (bestStrategy) {
            case VISIBILITY:
                return waitForElementToBeVisible(locator, elementDescription);
            case CLICKABLE:
                return waitForElementToBeClickable(locator, elementDescription);
            case PRESENCE:
                return waitForElementToBePresent(locator, elementDescription);
            default:
                return waitForElementToBeVisible(locator, elementDescription);
        }
    }
    
    private String generateProfileKey(By locator, String description) {
        return testContext + ":" + locator.toString() + ":" + (description != null ? description : "");
    }
    
    private WaitProfile getOrCreateWaitProfile(String profileKey) {
        return waitProfiles.computeIfAbsent(profileKey, k -> new WaitProfile());
    }
    
    private void updateWaitProfile(String profileKey, WaitProfile profile) {
        waitProfiles.put(profileKey, profile);
        // Could persist to historical data here if needed
    }
    
    private int calculateDynamicTimeout(WaitProfile profile, WaitType waitType) {
        WaitStats stats = profile.getStatsForType(waitType);
        
        if (stats.totalAttempts == 0) {
            // No historical data, use default
            return getDefaultTimeoutForWaitType(waitType);
        }
        
        // Calculate based on historical performance
        double successRate = (double) stats.successCount / stats.totalAttempts;
        long averageSuccessTime = stats.averageSuccessTime;
        
        int timeout;
        
        if (successRate > 0.8) {
            // High success rate, use average + buffer
            timeout = (int) (averageSuccessTime / 1000) + 10;
        } else if (successRate > 0.5) {
            // Medium success rate, use average + larger buffer
            timeout = (int) (averageSuccessTime / 1000) + 20;
        } else {
            // Low success rate, use maximum timeout
            timeout = MAX_WAIT_SECONDS;
        }
        
        // Ensure within bounds
        return Math.max(MIN_WAIT_SECONDS, Math.min(MAX_WAIT_SECONDS, timeout));
    }
    
    private int getDefaultTimeoutForWaitType(WaitType waitType) {
        switch (waitType) {
            case VISIBILITY:
                return DEFAULT_WAIT_SECONDS;
            case CLICKABLE:
                return DEFAULT_WAIT_SECONDS + 10; // Clickable usually takes longer
            case PRESENCE:
                return DEFAULT_WAIT_SECONDS - 10; // Presence is usually faster
            default:
                return DEFAULT_WAIT_SECONDS;
        }
    }
    
    private WebElement executeWaitCondition(WebDriverWait wait, By locator, WaitType waitType) {
        switch (waitType) {
            case VISIBILITY:
                return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
            case CLICKABLE:
                return wait.until(ExpectedConditions.elementToBeClickable(locator));
            case PRESENCE:
                return wait.until(ExpectedConditions.presenceOfElementLocated(locator));
            default:
                return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
        }
    }
    
    /**
     * Get wait performance statistics
     */
    public static WaitPerformanceStats getPerformanceStats() {
        WaitPerformanceStats stats = new WaitPerformanceStats();
        stats.totalProfiles = waitProfiles.size();
        
        for (WaitProfile profile : waitProfiles.values()) {
            stats.totalAttempts += profile.getTotalAttempts();
            stats.totalSuccesses += profile.getTotalSuccesses();
            
            if (profile.averageWaitTime > stats.longestAverageWait) {
                stats.longestAverageWait = profile.averageWaitTime;
            }
        }
        
        stats.overallSuccessRate = stats.totalAttempts > 0 ? 
            (double) stats.totalSuccesses / stats.totalAttempts : 0.0;
        
        return stats;
    }
    
    /**
     * Reset wait profiles (useful for testing)
     */
    public static void resetProfiles() {
        waitProfiles.clear();
        logger.info("Wait profiles reset");
    }
    
    // Enums and inner classes
    public enum WaitType {
        VISIBILITY,
        CLICKABLE,
        PRESENCE
    }
    
    private static class WaitProfile {
        private final Map<WaitType, WaitStats> waitStats = new ConcurrentHashMap<>();
        private long averageWaitTime = 0;
        private long lastUpdated = System.currentTimeMillis();
        
        void recordSuccess(WaitType waitType, long actualWaitTime) {
            WaitStats stats = waitStats.computeIfAbsent(waitType, k -> new WaitStats());
            stats.recordSuccess(actualWaitTime);
            updateAverageWaitTime();
        }
        
        void recordFailure(WaitType waitType, long actualWaitTime) {
            WaitStats stats = waitStats.computeIfAbsent(waitType, k -> new WaitStats());
            stats.recordFailure(actualWaitTime);
            updateAverageWaitTime();
        }
        
        WaitStats getStatsForType(WaitType waitType) {
            return waitStats.computeIfAbsent(waitType, k -> new WaitStats());
        }
        
        WaitType getBestWaitStrategy() {
            WaitType best = WaitType.VISIBILITY;
            double bestRate = 0.0;
            
            for (Map.Entry<WaitType, WaitStats> entry : waitStats.entrySet()) {
                WaitStats stats = entry.getValue();
                if (stats.totalAttempts > 0) {
                    double rate = (double) stats.successCount / stats.totalAttempts;
                    if (rate > bestRate) {
                        bestRate = rate;
                        best = entry.getKey();
                    }
                }
            }
            
            return best;
        }
        
        int getTotalAttempts() {
            return waitStats.values().stream().mapToInt(s -> s.totalAttempts).sum();
        }
        
        int getTotalSuccesses() {
            return waitStats.values().stream().mapToInt(s -> s.successCount).sum();
        }
        
        private void updateAverageWaitTime() {
            long totalTime = 0;
            int totalAttempts = 0;
            
            for (WaitStats stats : waitStats.values()) {
                totalTime += stats.totalWaitTime;
                totalAttempts += stats.totalAttempts;
            }
            
            averageWaitTime = totalAttempts > 0 ? totalTime / totalAttempts : 0;
            lastUpdated = System.currentTimeMillis();
        }
    }
    
    private static class WaitStats {
        int totalAttempts = 0;
        int successCount = 0;
        int failureCount = 0;
        long totalWaitTime = 0;
        long averageSuccessTime = 0;
        
        void recordSuccess(long waitTime) {
            totalAttempts++;
            successCount++;
            totalWaitTime += waitTime;
            
            // Update running average for success times
            if (successCount == 1) {
                averageSuccessTime = waitTime;
            } else {
                averageSuccessTime = ((averageSuccessTime * (successCount - 1)) + waitTime) / successCount;
            }
        }
        
        void recordFailure(long waitTime) {
            totalAttempts++;
            failureCount++;
            totalWaitTime += waitTime;
        }
    }
    
    public static class WaitPerformanceStats {
        public int totalProfiles;
        public int totalAttempts;
        public int totalSuccesses;
        public double overallSuccessRate;
        public long longestAverageWait;
        
        @Override
        public String toString() {
            return String.format("WaitPerformanceStats{profiles=%d, attempts=%d, successRate=%.2f%%, maxAvgWait=%dms}", 
                totalProfiles, totalAttempts, overallSuccessRate * 100, longestAverageWait);
        }
    }
}