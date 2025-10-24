package Utilities;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

public class TestExecutionData {
    private String executionId;
    private LocalDateTime timestamp;
    private String environment;
    private String browser;
    private String buildNumber;
    private String branch;
    private ExecutionSummary summary;
    private List<ScenarioResult> scenarios;
    private Map<String, Object> performanceMetrics;
    
    public TestExecutionData() {
        this.executionId = generateExecutionId();
        this.timestamp = LocalDateTime.now();
    }
    
    private String generateExecutionId() {
        return "EXEC_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
    }
    
    // Getters and Setters
    public String getExecutionId() { return executionId; }
    public void setExecutionId(String executionId) { this.executionId = executionId; }
    
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    
    public String getEnvironment() { return environment; }
    public void setEnvironment(String environment) { this.environment = environment; }
    
    public String getBrowser() { return browser; }
    public void setBrowser(String browser) { this.browser = browser; }
    
    public String getBuildNumber() { return buildNumber; }
    public void setBuildNumber(String buildNumber) { this.buildNumber = buildNumber; }
    
    public String getBranch() { return branch; }
    public void setBranch(String branch) { this.branch = branch; }
    
    public ExecutionSummary getSummary() { return summary; }
    public void setSummary(ExecutionSummary summary) { this.summary = summary; }
    
    public List<ScenarioResult> getScenarios() { return scenarios; }
    public void setScenarios(List<ScenarioResult> scenarios) { this.scenarios = scenarios; }
    
    public Map<String, Object> getPerformanceMetrics() { return performanceMetrics; }
    public void setPerformanceMetrics(Map<String, Object> performanceMetrics) { this.performanceMetrics = performanceMetrics; }
    
    public static class ExecutionSummary {
        private int totalScenarios;
        private int passed;
        private int failed;
        private int skipped;
        private int retried;
        private long totalExecutionTime;
        private double passRate;
        private double averageExecutionTime;
        
        public ExecutionSummary() {}
        
        public ExecutionSummary(int total, int passed, int failed, int skipped, int retried, long totalTime) {
            this.totalScenarios = total;
            this.passed = passed;
            this.failed = failed;
            this.skipped = skipped;
            this.retried = retried;
            this.totalExecutionTime = totalTime;
            this.passRate = total > 0 ? (double) passed / total * 100 : 0;
            this.averageExecutionTime = total > 0 ? (double) totalTime / total : 0;
        }
        
        // Getters and Setters
        public int getTotalScenarios() { return totalScenarios; }
        public void setTotalScenarios(int totalScenarios) { this.totalScenarios = totalScenarios; }
        
        public int getPassed() { return passed; }
        public void setPassed(int passed) { this.passed = passed; }
        
        public int getFailed() { return failed; }
        public void setFailed(int failed) { this.failed = failed; }
        
        public int getSkipped() { return skipped; }
        public void setSkipped(int skipped) { this.skipped = skipped; }
        
        public int getRetried() { return retried; }
        public void setRetried(int retried) { this.retried = retried; }
        
        public long getTotalExecutionTime() { return totalExecutionTime; }
        public void setTotalExecutionTime(long totalExecutionTime) { this.totalExecutionTime = totalExecutionTime; }
        
        public double getPassRate() { return passRate; }
        public void setPassRate(double passRate) { this.passRate = passRate; }
        
        public double getAverageExecutionTime() { return averageExecutionTime; }
        public void setAverageExecutionTime(double averageExecutionTime) { this.averageExecutionTime = averageExecutionTime; }
    }
    
    public static class ScenarioResult {
        private String name;
        private String status;
        private long duration;
        private int executionCount;
        private String errorCategory;
        private boolean isFlaky;
        private List<String> tags;
        
        public ScenarioResult() {}
        
        public ScenarioResult(String name, String status, long duration, int executionCount) {
            this.name = name;
            this.status = status;
            this.duration = duration;
            this.executionCount = executionCount;
            this.isFlaky = executionCount > 1;
        }
        
        // Getters and Setters
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        
        public long getDuration() { return duration; }
        public void setDuration(long duration) { this.duration = duration; }
        
        public int getExecutionCount() { return executionCount; }
        public void setExecutionCount(int executionCount) { this.executionCount = executionCount; }
        
        public String getErrorCategory() { return errorCategory; }
        public void setErrorCategory(String errorCategory) { this.errorCategory = errorCategory; }
        
        public boolean isFlaky() { return isFlaky; }
        public void setFlaky(boolean flaky) { isFlaky = flaky; }
        
        public List<String> getTags() { return tags; }
        public void setTags(List<String> tags) { this.tags = tags; }
    }
}