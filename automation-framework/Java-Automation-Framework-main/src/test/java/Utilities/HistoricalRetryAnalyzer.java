package Utilities;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Analyzes historical retry patterns to make intelligent retry decisions
 */
public class HistoricalRetryAnalyzer {
    private static final Logger logger = LoggerFactory.getLogger(HistoricalRetryAnalyzer.class);
    private static final String RETRY_HISTORY_DIR = "target/retry-history";
    private static final String RETRY_DECISIONS_FILE = RETRY_HISTORY_DIR + "/retry-decisions.json";
    private static final String RETRY_PATTERNS_FILE = RETRY_HISTORY_DIR + "/retry-patterns.json";
    private static final int MAX_HISTORY_RECORDS = 500;
    
    private final Gson gson;
    private final Map<String, RetryPattern> retryPatterns = new ConcurrentHashMap<>();
    
    public HistoricalRetryAnalyzer() {
        this.gson = new GsonBuilder()
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
                .setPrettyPrinting()
                .create();
        ensureDirectoryExists();
        loadRetryPatterns();
    }
    
    private void ensureDirectoryExists() {
        try {
            Path dir = Paths.get(RETRY_HISTORY_DIR);
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                logger.info("Created retry history directory: {}", RETRY_HISTORY_DIR);
            }
        } catch (IOException e) {
            logger.error("Failed to create retry history directory", e);
        }
    }
    
    /**
     * Record a retry decision for future learning
     */
    public void recordRetryDecision(String testKey, SmartRetryAnalyzer.FailureAnalysis analysis, boolean retryDecision) {
        try {
            RetryDecisionRecord record = new RetryDecisionRecord();
            record.timestamp = analysis.timestamp;
            record.testKey = testKey;
            record.errorCategory = analysis.category;
            record.errorMessage = analysis.errorMessage;
            record.retryStrategy = analysis.retryStrategy;
            record.retryDecision = retryDecision;
            
            // Load existing records
            List<RetryDecisionRecord> records = loadRetryDecisions();
            records.add(0, record); // Add to beginning (most recent first)
            
            // Keep only recent records
            if (records.size() > MAX_HISTORY_RECORDS) {
                records = records.subList(0, MAX_HISTORY_RECORDS);
            }
            
            // Save updated records
            saveRetryDecisions(records);
            
            // Update patterns
            updateRetryPatterns(testKey, analysis, retryDecision);
            
        } catch (Exception e) {
            logger.error("Failed to record retry decision", e);
        }
    }
    
    /**
     * Get probability of success based on historical data
     */
    public double getProbabilityOfSuccess(String testKey, SmartRetryAnalyzer.ErrorCategory category, int attemptNumber) {
        RetryPattern pattern = retryPatterns.get(testKey);
        if (pattern == null) {
            // No historical data, use category-based probability
            return getCategoryBasedProbability(category, attemptNumber);
        }
        
        CategoryStats categoryStats = pattern.categoryStats.get(category);
        if (categoryStats == null) {
            return getCategoryBasedProbability(category, attemptNumber);
        }
        
        // Calculate success probability based on historical attempts
        AttemptStats attemptStats = categoryStats.attemptStats.get(attemptNumber);
        if (attemptStats == null || attemptStats.totalAttempts == 0) {
            // Fall back to overall category probability
            return (double) categoryStats.totalSuccesses / Math.max(1, categoryStats.totalAttempts);
        }
        
        return (double) attemptStats.successes / attemptStats.totalAttempts;
    }
    
    private double getCategoryBasedProbability(SmartRetryAnalyzer.ErrorCategory category, int attemptNumber) {
        // Default probabilities based on error category and attempt number
        Map<SmartRetryAnalyzer.ErrorCategory, double[]> defaultProbabilities = new HashMap<>();
        
        // [attempt1, attempt2, attempt3, attempt4+]
        defaultProbabilities.put(SmartRetryAnalyzer.ErrorCategory.TIMEOUT, new double[]{0.7, 0.5, 0.3, 0.1});
        defaultProbabilities.put(SmartRetryAnalyzer.ErrorCategory.ELEMENT_NOT_FOUND, new double[]{0.8, 0.6, 0.4, 0.2});
        defaultProbabilities.put(SmartRetryAnalyzer.ErrorCategory.STALE_ELEMENT, new double[]{0.9, 0.7, 0.5, 0.3});
        defaultProbabilities.put(SmartRetryAnalyzer.ErrorCategory.NETWORK_ISSUE, new double[]{0.6, 0.4, 0.2, 0.1});
        defaultProbabilities.put(SmartRetryAnalyzer.ErrorCategory.ELEMENT_NOT_INTERACTABLE, new double[]{0.8, 0.6, 0.4, 0.2});
        defaultProbabilities.put(SmartRetryAnalyzer.ErrorCategory.ASSERTION_FAILURE, new double[]{0.1, 0.05, 0.02, 0.01});
        
        double[] probabilities = defaultProbabilities.getOrDefault(category, new double[]{0.5, 0.3, 0.2, 0.1});
        int index = Math.min(attemptNumber - 1, probabilities.length - 1);
        return probabilities[Math.max(0, index)];
    }
    
    /**
     * Get retry recommendations based on historical patterns
     */
    public RetryRecommendation getRetryRecommendation(String testKey, SmartRetryAnalyzer.ErrorCategory category) {
        RetryRecommendation recommendation = new RetryRecommendation();
        recommendation.testKey = testKey;
        recommendation.category = category;
        
        RetryPattern pattern = retryPatterns.get(testKey);
        if (pattern != null) {
            CategoryStats stats = pattern.categoryStats.get(category);
            if (stats != null) {
                recommendation.historicalSuccessRate = (double) stats.totalSuccesses / Math.max(1, stats.totalAttempts);
                recommendation.averageAttemptsToSuccess = stats.averageAttemptsToSuccess;
                recommendation.recommendedMaxAttempts = calculateRecommendedMaxAttempts(stats);
                recommendation.hasHistoricalData = true;
            }
        }
        
        if (!recommendation.hasHistoricalData) {
            // Use default recommendations
            recommendation.historicalSuccessRate = getCategoryBasedProbability(category, 1);
            recommendation.recommendedMaxAttempts = getDefaultMaxAttempts(category);
            recommendation.averageAttemptsToSuccess = 1.5;
        }
        
        return recommendation;
    }
    
    private int calculateRecommendedMaxAttempts(CategoryStats stats) {
        // Base recommendation on success rate and average attempts
        if (stats.totalSuccesses == 0) {
            return 1; // Don't retry if historically never successful
        }
        
        double successRate = (double) stats.totalSuccesses / stats.totalAttempts;
        
        if (successRate > 0.7) {
            return Math.min(4, (int) Math.ceil(stats.averageAttemptsToSuccess * 1.5));
        } else if (successRate > 0.3) {
            return Math.min(3, (int) Math.ceil(stats.averageAttemptsToSuccess * 1.2));
        } else {
            return 1; // Low success rate, minimal retries
        }
    }
    
    private int getDefaultMaxAttempts(SmartRetryAnalyzer.ErrorCategory category) {
        switch (category) {
            case STALE_ELEMENT:
                return 4;
            case ELEMENT_NOT_FOUND:
                return 3;
            case TIMEOUT:
                return 3;
            case ELEMENT_NOT_INTERACTABLE:
                return 3;
            case NETWORK_ISSUE:
                return 2;
            case ASSERTION_FAILURE:
                return 0;
            default:
                return 2;
        }
    }
    
    /**
     * Generate insights report based on historical data
     */
    public RetryInsightsReport generateInsightsReport() {
        RetryInsightsReport report = new RetryInsightsReport();
        report.totalTests = retryPatterns.size();
        report.totalRetryDecisions = retryPatterns.values().stream()
                .mapToInt(pattern -> pattern.categoryStats.values().stream()
                        .mapToInt(stats -> stats.totalAttempts).sum())
                .sum();
        
        // Find most problematic tests
        report.mostProblematicTests = retryPatterns.entrySet().stream()
                .sorted((e1, e2) -> Integer.compare(
                        e2.getValue().getTotalFailures(),
                        e1.getValue().getTotalFailures()))
                .limit(10)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
        
        // Category statistics
        report.categoryInsights = new HashMap<>();
        for (SmartRetryAnalyzer.ErrorCategory category : SmartRetryAnalyzer.ErrorCategory.values()) {
            CategoryInsight insight = new CategoryInsight();
            insight.category = category;
            
            List<CategoryStats> categoryStats = retryPatterns.values().stream()
                    .map(pattern -> pattern.categoryStats.get(category))
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
            
            if (!categoryStats.isEmpty()) {
                insight.totalOccurrences = categoryStats.stream().mapToInt(s -> s.totalAttempts).sum();
                insight.totalSuccesses = categoryStats.stream().mapToInt(s -> s.totalSuccesses).sum();
                insight.successRate = (double) insight.totalSuccesses / insight.totalOccurrences;
                insight.averageAttemptsToSuccess = categoryStats.stream()
                        .mapToDouble(s -> s.averageAttemptsToSuccess)
                        .average()
                        .orElse(0.0);
                
                report.categoryInsights.put(category, insight);
            }
        }
        
        return report;
    }
    
    private void updateRetryPatterns(String testKey, SmartRetryAnalyzer.FailureAnalysis analysis, boolean retryDecision) {
        RetryPattern pattern = retryPatterns.computeIfAbsent(testKey, k -> new RetryPattern());
        pattern.testKey = testKey;
        pattern.lastUpdated = LocalDateTime.now();
        
        CategoryStats categoryStats = pattern.categoryStats.computeIfAbsent(
                analysis.category, k -> new CategoryStats());
        categoryStats.category = analysis.category;
        categoryStats.totalAttempts++;
        
        if (retryDecision) {
            // This will be updated when we learn the outcome
            categoryStats.totalRetryAttempts++;
        }
        
        saveRetryPatterns();
    }
    
    public void recordRetryOutcome(String testKey, SmartRetryAnalyzer.ErrorCategory category, 
                                   int attemptNumber, boolean success) {
        RetryPattern pattern = retryPatterns.get(testKey);
        if (pattern != null) {
            CategoryStats categoryStats = pattern.categoryStats.get(category);
            if (categoryStats != null) {
                if (success) {
                    categoryStats.totalSuccesses++;
                    categoryStats.updateAverageAttemptsToSuccess(attemptNumber);
                }
                
                AttemptStats attemptStats = categoryStats.attemptStats.computeIfAbsent(
                        attemptNumber, k -> new AttemptStats());
                attemptStats.attemptNumber = attemptNumber;
                attemptStats.totalAttempts++;
                if (success) {
                    attemptStats.successes++;
                }
                
                saveRetryPatterns();
            }
        }
    }
    
    private List<RetryDecisionRecord> loadRetryDecisions() {
        try {
            File file = new File(RETRY_DECISIONS_FILE);
            if (!file.exists()) {
                return new ArrayList<>();
            }
            
            try (FileReader reader = new FileReader(file)) {
                Type listType = new TypeToken<List<RetryDecisionRecord>>(){}.getType();
                List<RetryDecisionRecord> records = gson.fromJson(reader, listType);
                return records != null ? records : new ArrayList<>();
            }
        } catch (IOException e) {
            logger.error("Failed to load retry decisions", e);
            return new ArrayList<>();
        }
    }
    
    private void saveRetryDecisions(List<RetryDecisionRecord> records) {
        try (FileWriter writer = new FileWriter(RETRY_DECISIONS_FILE)) {
            gson.toJson(records, writer);
        } catch (IOException e) {
            logger.error("Failed to save retry decisions", e);
        }
    }
    
    private void loadRetryPatterns() {
        try {
            File file = new File(RETRY_PATTERNS_FILE);
            if (!file.exists()) {
                return;
            }
            
            try (FileReader reader = new FileReader(file)) {
                Type mapType = new TypeToken<Map<String, RetryPattern>>(){}.getType();
                Map<String, RetryPattern> patterns = gson.fromJson(reader, mapType);
                if (patterns != null) {
                    retryPatterns.clear();
                    retryPatterns.putAll(patterns);
                    logger.info("Loaded {} retry patterns from history", patterns.size());
                }
            }
        } catch (IOException e) {
            logger.error("Failed to load retry patterns", e);
        }
    }
    
    private void saveRetryPatterns() {
        try (FileWriter writer = new FileWriter(RETRY_PATTERNS_FILE)) {
            gson.toJson(retryPatterns, writer);
        } catch (IOException e) {
            logger.error("Failed to save retry patterns", e);
        }
    }
    
    // Data classes
    public static class RetryDecisionRecord {
        public LocalDateTime timestamp;
        public String testKey;
        public SmartRetryAnalyzer.ErrorCategory errorCategory;
        public String errorMessage;
        public SmartRetryAnalyzer.RetryStrategy retryStrategy;
        public boolean retryDecision;
    }
    
    public static class RetryPattern {
        public String testKey;
        public LocalDateTime lastUpdated;
        public Map<SmartRetryAnalyzer.ErrorCategory, CategoryStats> categoryStats = new HashMap<>();
        
        public int getTotalFailures() {
            return categoryStats.values().stream().mapToInt(s -> s.totalAttempts).sum();
        }
    }
    
    public static class CategoryStats {
        public SmartRetryAnalyzer.ErrorCategory category;
        public int totalAttempts = 0;
        public int totalSuccesses = 0;
        public int totalRetryAttempts = 0;
        public double averageAttemptsToSuccess = 0.0;
        public Map<Integer, AttemptStats> attemptStats = new HashMap<>();
        
        public void updateAverageAttemptsToSuccess(int attemptNumber) {
            if (totalSuccesses > 0) {
                averageAttemptsToSuccess = ((averageAttemptsToSuccess * (totalSuccesses - 1)) + attemptNumber) / totalSuccesses;
            }
        }
    }
    
    public static class AttemptStats {
        public int attemptNumber;
        public int totalAttempts = 0;
        public int successes = 0;
    }
    
    public static class RetryRecommendation {
        public String testKey;
        public SmartRetryAnalyzer.ErrorCategory category;
        public double historicalSuccessRate;
        public double averageAttemptsToSuccess;
        public int recommendedMaxAttempts;
        public boolean hasHistoricalData;
    }
    
    public static class RetryInsightsReport {
        public int totalTests;
        public int totalRetryDecisions;
        public List<String> mostProblematicTests;
        public Map<SmartRetryAnalyzer.ErrorCategory, CategoryInsight> categoryInsights;
    }
    
    public static class CategoryInsight {
        public SmartRetryAnalyzer.ErrorCategory category;
        public int totalOccurrences;
        public int totalSuccesses;
        public double successRate;
        public double averageAttemptsToSuccess;
    }
}