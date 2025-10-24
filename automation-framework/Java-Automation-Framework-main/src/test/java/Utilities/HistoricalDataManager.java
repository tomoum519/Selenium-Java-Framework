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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class HistoricalDataManager {
    private static final Logger logger = LoggerFactory.getLogger(HistoricalDataManager.class);
    private static final String HISTORICAL_DATA_DIR = "target/historical-data";
    private static final String EXECUTION_DATA_FILE = HISTORICAL_DATA_DIR + "/executions.json";
    private static final String TRENDS_DATA_FILE = HISTORICAL_DATA_DIR + "/trends.json";
    private static final int MAX_HISTORICAL_RECORDS = 100;
    
    private final Gson gson;
    
    public HistoricalDataManager() {
        this.gson = new GsonBuilder()
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
                .setPrettyPrinting()
                .create();
        ensureDirectoryExists();
    }
    
    private void ensureDirectoryExists() {
        try {
            Path dir = Paths.get(HISTORICAL_DATA_DIR);
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
                logger.info("Created historical data directory: {}", HISTORICAL_DATA_DIR);
            }
        } catch (IOException e) {
            logger.error("Failed to create historical data directory", e);
        }
    }
    
    public void saveExecutionData(TestExecutionData executionData) {
        try {
            List<TestExecutionData> executions = loadExecutionHistory();
            executions.add(0, executionData); // Add to beginning (most recent first)
            
            // Keep only the most recent records
            if (executions.size() > MAX_HISTORICAL_RECORDS) {
                executions = executions.subList(0, MAX_HISTORICAL_RECORDS);
            }
            
            try (FileWriter writer = new FileWriter(EXECUTION_DATA_FILE)) {
                gson.toJson(executions, writer);
            }
            
            // Update trends data
            updateTrendsData(executions);
            
            logger.info("Saved execution data: {}", executionData.getExecutionId());
        } catch (IOException e) {
            logger.error("Failed to save execution data", e);
        }
    }
    
    public List<TestExecutionData> loadExecutionHistory() {
        try {
            File file = new File(EXECUTION_DATA_FILE);
            if (!file.exists()) {
                return new ArrayList<>();
            }
            
            try (FileReader reader = new FileReader(file)) {
                Type listType = new TypeToken<List<TestExecutionData>>(){}.getType();
                List<TestExecutionData> executions = gson.fromJson(reader, listType);
                return executions != null ? executions : new ArrayList<>();
            }
        } catch (IOException e) {
            logger.error("Failed to load execution history", e);
            return new ArrayList<>();
        }
    }
    
    public List<TestExecutionData> getExecutionsByDateRange(LocalDateTime startDate, LocalDateTime endDate) {
        return loadExecutionHistory().stream()
                .filter(exec -> exec.getTimestamp().isAfter(startDate) && exec.getTimestamp().isBefore(endDate))
                .collect(Collectors.toList());
    }
    
    public List<TestExecutionData> getRecentExecutions(int count) {
        List<TestExecutionData> executions = loadExecutionHistory();
        return executions.subList(0, Math.min(count, executions.size()));
    }
    
    private void updateTrendsData(List<TestExecutionData> executions) {
        try {
            TrendsData trends = calculateTrends(executions);
            
            try (FileWriter writer = new FileWriter(TRENDS_DATA_FILE)) {
                gson.toJson(trends, writer);
            }
            
            logger.info("Updated trends data");
        } catch (IOException e) {
            logger.error("Failed to update trends data", e);
        }
    }
    
    private TrendsData calculateTrends(List<TestExecutionData> executions) {
        TrendsData trends = new TrendsData();
        
        if (executions.isEmpty()) {
            return trends;
        }
        
        // Calculate pass rate trend (last 30 executions)
        List<TestExecutionData> recent = executions.stream()
                .limit(30)
                .collect(Collectors.toList());
        
        trends.passRateTrend = recent.stream()
                .mapToDouble(exec -> exec.getSummary() != null ? exec.getSummary().getPassRate() : 0)
                .toArray();
        
        // Calculate execution time trend
        trends.executionTimeTrend = recent.stream()
                .mapToLong(exec -> exec.getSummary() != null ? exec.getSummary().getTotalExecutionTime() : 0)
                .toArray();
        
        // Calculate daily statistics for last 14 days
        trends.dailyStats = calculateDailyStats(executions);
        
        // Identify flaky tests
        trends.flakyTests = identifyFlakyTests(executions);
        
        // Performance regression detection
        trends.performanceRegressions = detectPerformanceRegressions(executions);
        
        return trends;
    }
    
    private Map<String, DailyStats> calculateDailyStats(List<TestExecutionData> executions) {
        Map<String, DailyStats> dailyStats = new LinkedHashMap<>();
        
        // Group executions by date
        Map<LocalDate, List<TestExecutionData>> groupedByDate = executions.stream()
                .collect(Collectors.groupingBy(exec -> exec.getTimestamp().toLocalDate()));
        
        // Calculate stats for each day
        for (Map.Entry<LocalDate, List<TestExecutionData>> entry : groupedByDate.entrySet()) {
            LocalDate date = entry.getKey();
            List<TestExecutionData> dayExecutions = entry.getValue();
            
            DailyStats stats = new DailyStats();
            stats.date = date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            stats.totalExecutions = dayExecutions.size();
            stats.averagePassRate = dayExecutions.stream()
                    .mapToDouble(exec -> exec.getSummary() != null ? exec.getSummary().getPassRate() : 0)
                    .average()
                    .orElse(0);
            stats.totalExecutionTime = dayExecutions.stream()
                    .mapToLong(exec -> exec.getSummary() != null ? exec.getSummary().getTotalExecutionTime() : 0)
                    .sum();
            
            dailyStats.put(stats.date, stats);
        }
        
        return dailyStats;
    }
    
    private List<FlakyTest> identifyFlakyTests(List<TestExecutionData> executions) {
        Map<String, List<TestExecutionData.ScenarioResult>> scenarioHistory = new HashMap<>();
        
        // Group scenarios by name across all executions
        for (TestExecutionData execution : executions) {
            if (execution.getScenarios() != null) {
                for (TestExecutionData.ScenarioResult scenario : execution.getScenarios()) {
                    scenarioHistory.computeIfAbsent(scenario.getName(), k -> new ArrayList<>()).add(scenario);
                }
            }
        }
        
        List<FlakyTest> flakyTests = new ArrayList<>();
        
        for (Map.Entry<String, List<TestExecutionData.ScenarioResult>> entry : scenarioHistory.entrySet()) {
            String scenarioName = entry.getKey();
            List<TestExecutionData.ScenarioResult> results = entry.getValue();
            
            if (results.size() >= 5) { // Need at least 5 executions to determine flakiness
                long passCount = results.stream().mapToLong(r -> "PASSED".equals(r.getStatus()) ? 1 : 0).sum();
                long failCount = results.stream().mapToLong(r -> "FAILED".equals(r.getStatus()) ? 1 : 0).sum();
                long retryCount = results.stream().mapToLong(TestExecutionData.ScenarioResult::getExecutionCount).sum();
                
                // Consider it flaky if it has both passes and failures, or frequent retries
                if ((passCount > 0 && failCount > 0) || retryCount > results.size() * 1.5) {
                    FlakyTest flakyTest = new FlakyTest();
                    flakyTest.name = scenarioName;
                    flakyTest.totalExecutions = results.size();
                    flakyTest.passCount = (int) passCount;
                    flakyTest.failCount = (int) failCount;
                    flakyTest.flakyScore = calculateFlakyScore(passCount, failCount, results.size());
                    flakyTests.add(flakyTest);
                }
            }
        }
        
        // Sort by flaky score descending
        flakyTests.sort((a, b) -> Double.compare(b.flakyScore, a.flakyScore));
        
        return flakyTests.stream().limit(10).collect(Collectors.toList()); // Top 10 flaky tests
    }
    
    private double calculateFlakyScore(long passCount, long failCount, int totalExecutions) {
        if (totalExecutions == 0) return 0;
        
        // Flaky score based on how often it switches between pass/fail
        double passRate = (double) passCount / totalExecutions;
        double failRate = (double) failCount / totalExecutions;
        
        // Higher score for tests that are neither always passing nor always failing
        return 1 - Math.abs(passRate - 0.5) * 2;
    }
    
    private List<PerformanceRegression> detectPerformanceRegressions(List<TestExecutionData> executions) {
        List<PerformanceRegression> regressions = new ArrayList<>();
        
        if (executions.size() < 10) {
            return regressions; // Need enough data to detect trends
        }
        
        // Group scenarios by name to track performance over time
        Map<String, List<TestExecutionData.ScenarioResult>> scenarioHistory = new HashMap<>();
        
        for (TestExecutionData execution : executions) {
            if (execution.getScenarios() != null) {
                for (TestExecutionData.ScenarioResult scenario : execution.getScenarios()) {
                    scenarioHistory.computeIfAbsent(scenario.getName(), k -> new ArrayList<>()).add(scenario);
                }
            }
        }
        
        for (Map.Entry<String, List<TestExecutionData.ScenarioResult>> entry : scenarioHistory.entrySet()) {
            String scenarioName = entry.getKey();
            List<TestExecutionData.ScenarioResult> results = entry.getValue();
            
            if (results.size() >= 10) {
                // Sort by execution time to get recent data
                results.sort((a, b) -> Long.compare(b.getDuration(), a.getDuration()));
                
                // Compare recent average to historical average
                List<TestExecutionData.ScenarioResult> recent = results.subList(0, Math.min(5, results.size()));
                List<TestExecutionData.ScenarioResult> historical = results.subList(Math.min(5, results.size()), results.size());
                
                double recentAvg = recent.stream().mapToLong(TestExecutionData.ScenarioResult::getDuration).average().orElse(0);
                double historicalAvg = historical.stream().mapToLong(TestExecutionData.ScenarioResult::getDuration).average().orElse(0);
                
                if (historicalAvg > 0 && recentAvg > historicalAvg * 1.2) { // 20% slower
                    PerformanceRegression regression = new PerformanceRegression();
                    regression.scenarioName = scenarioName;
                    regression.historicalAverage = historicalAvg;
                    regression.recentAverage = recentAvg;
                    regression.regressionPercentage = ((recentAvg - historicalAvg) / historicalAvg) * 100;
                    regressions.add(regression);
                }
            }
        }
        
        // Sort by regression percentage descending
        regressions.sort((a, b) -> Double.compare(b.regressionPercentage, a.regressionPercentage));
        
        return regressions.stream().limit(10).collect(Collectors.toList()); // Top 10 regressions
    }
    
    public TrendsData loadTrendsData() {
        try {
            File file = new File(TRENDS_DATA_FILE);
            if (!file.exists()) {
                return new TrendsData();
            }
            
            try (FileReader reader = new FileReader(file)) {
                TrendsData trends = gson.fromJson(reader, TrendsData.class);
                return trends != null ? trends : new TrendsData();
            }
        } catch (IOException e) {
            logger.error("Failed to load trends data", e);
            return new TrendsData();
        }
    }
    
    // Inner classes for trend data
    public static class TrendsData {
        public double[] passRateTrend = new double[0];
        public long[] executionTimeTrend = new long[0];
        public Map<String, DailyStats> dailyStats = new HashMap<>();
        public List<FlakyTest> flakyTests = new ArrayList<>();
        public List<PerformanceRegression> performanceRegressions = new ArrayList<>();
    }
    
    public static class DailyStats {
        public String date;
        public int totalExecutions;
        public double averagePassRate;
        public long totalExecutionTime;
    }
    
    public static class FlakyTest {
        public String name;
        public int totalExecutions;
        public int passCount;
        public int failCount;
        public double flakyScore;
    }
    
    public static class PerformanceRegression {
        public String scenarioName;
        public double historicalAverage;
        public double recentAverage;
        public double regressionPercentage;
    }
}