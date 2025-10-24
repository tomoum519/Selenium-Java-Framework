package Utilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

public class EnhancedDashboardGenerator {
    private static final Logger logger = LoggerFactory.getLogger(EnhancedDashboardGenerator.class);
    private final HistoricalDataManager historicalDataManager;
    
    public EnhancedDashboardGenerator() {
        this.historicalDataManager = new HistoricalDataManager();
    }
    
    public void generateDashboard(String outputPath) {
        try {
            List<TestExecutionData> recentExecutions = historicalDataManager.getRecentExecutions(30);
            HistoricalDataManager.TrendsData trends = historicalDataManager.loadTrendsData();
            
            generateEnhancedDashboard(outputPath, recentExecutions, trends);
            
            logger.info("Generated enhanced dashboard: {}", outputPath);
        } catch (Exception e) {
            logger.error("Failed to generate enhanced dashboard", e);
        }
    }
    
    private void generateEnhancedDashboard(String outputPath, List<TestExecutionData> executions, 
                                         HistoricalDataManager.TrendsData trends) throws IOException {
        try (FileWriter writer = new FileWriter(outputPath)) {
            StringBuilder html = new StringBuilder();
            
            // HTML Header
            html.append(getHtmlHeader());
            
            // Dashboard Body
            html.append("<body>\n");
            html.append("    <div class=\"dashboard-header\">\n");
            html.append("        <h1>🚀 Test Analytics Dashboard</h1>\n");
            html.append("        <p class=\"subtitle\">Comprehensive Test Execution Analytics & Trends</p>\n");
            html.append("        <p class=\"timestamp\">Generated: ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("</p>\n");
            html.append("    </div>\n");
            
            // Executive Summary
            html.append(generateExecutiveSummary(executions));
            
            // Trend Charts
            html.append(generateTrendCharts(trends));
            
            // Performance Analysis
            html.append(generatePerformanceAnalysis(trends, executions));
            
            // Quality Metrics
            html.append(generateQualityMetrics(trends));
            
            // Recent Executions Table
            html.append(generateRecentExecutionsTable(executions));
            
            // JavaScript for charts
            html.append(getJavaScript(trends, executions));
            
            html.append("</body></html>\n");
            
            writer.write(html.toString());
        }
    }
    
    private String getHtmlHeader() {
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>Test Analytics Dashboard</title>
                <script src="https://cdn.jsdelivr.net/npm/chart.js"></script>
                <script src="https://cdn.jsdelivr.net/npm/date-fns@2.29.3/index.min.js"></script>
                <link href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0/css/all.min.css" rel="stylesheet">
                <style>
                    * {
                        margin: 0;
                        padding: 0;
                        box-sizing: border-box;
                    }
                    
                    body {
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Arial, sans-serif;
                        background: linear-gradient(135deg, #f5f7fa 0%, #c3cfe2 100%);
                        min-height: 100vh;
                        padding: 20px;
                        line-height: 1.6;
                    }
                    
                    .dashboard-header {
                        text-align: center;
                        margin-bottom: 40px;
                        background: white;
                        padding: 30px;
                        border-radius: 15px;
                        box-shadow: 0 8px 25px rgba(0,0,0,0.1);
                    }
                    
                    .dashboard-header h1 {
                        font-size: 2.5em;
                        background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
                        -webkit-background-clip: text;
                        -webkit-text-fill-color: transparent;
                        background-clip: text;
                        margin-bottom: 10px;
                    }
                    
                    .subtitle {
                        color: #666;
                        font-size: 1.2em;
                    }
                    
                    .timestamp {
                        color: #888;
                        font-size: 0.9em;
                        margin-top: 10px;
                    }
                    
                    .dashboard-grid {
                        display: grid;
                        grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
                        gap: 25px;
                        margin-bottom: 30px;
                    }
                    
                    .card {
                        background: white;
                        border-radius: 15px;
                        padding: 25px;
                        box-shadow: 0 5px 15px rgba(0,0,0,0.08);
                        transition: transform 0.3s ease, box-shadow 0.3s ease;
                    }
                    
                    .card:hover {
                        transform: translateY(-5px);
                        box-shadow: 0 10px 30px rgba(0,0,0,0.15);
                    }
                    
                    .card h3 {
                        color: #333;
                        margin-bottom: 20px;
                        display: flex;
                        align-items: center;
                        font-size: 1.3em;
                    }
                    
                    .card h3 i {
                        margin-right: 10px;
                        color: #667eea;
                    }
                    
                    .metric-card {
                        text-align: center;
                        background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
                        color: white;
                    }
                    
                    .metric-number {
                        font-size: 3em;
                        font-weight: bold;
                        display: block;
                        margin-bottom: 5px;
                    }
                    
                    .metric-label {
                        font-size: 1.1em;
                        opacity: 0.9;
                    }
                    
                    .chart-container {
                        position: relative;
                        height: 300px;
                        margin: 20px 0;
                    }
                    
                    .trend-indicator {
                        display: inline-flex;
                        align-items: center;
                        margin-left: 10px;
                        font-size: 0.9em;
                    }
                    
                    .trend-up { color: #28a745; }
                    .trend-down { color: #dc3545; }
                    .trend-stable { color: #ffc107; }
                    
                    .table-container {
                        overflow-x: auto;
                        background: white;
                        border-radius: 15px;
                        box-shadow: 0 5px 15px rgba(0,0,0,0.08);
                        margin-top: 30px;
                    }
                    
                    table {
                        width: 100%;
                        border-collapse: collapse;
                    }
                    
                    th, td {
                        text-align: left;
                        padding: 15px;
                        border-bottom: 1px solid #eee;
                    }
                    
                    th {
                        background: #f8f9fa;
                        font-weight: 600;
                        color: #333;
                    }
                    
                    .status-badge {
                        padding: 5px 10px;
                        border-radius: 20px;
                        font-size: 0.8em;
                        font-weight: bold;
                    }
                    
                    .status-passed { background: #d4edda; color: #155724; }
                    .status-failed { background: #f8d7da; color: #721c24; }
                    .status-warning { background: #fff3cd; color: #856404; }
                    
                    .flaky-tests {
                        max-height: 400px;
                        overflow-y: auto;
                    }
                    
                    .flaky-item {
                        display: flex;
                        justify-content: space-between;
                        align-items: center;
                        padding: 10px 0;
                        border-bottom: 1px solid #eee;
                    }
                    
                    .flaky-name {
                        font-weight: 500;
                        flex: 1;
                    }
                    
                    .flaky-score {
                        background: #ff6b6b;
                        color: white;
                        padding: 5px 10px;
                        border-radius: 15px;
                        font-size: 0.8em;
                        font-weight: bold;
                    }
                    
                    .performance-regression {
                        padding: 10px 0;
                        border-bottom: 1px solid #eee;
                    }
                    
                    .regression-name {
                        font-weight: 500;
                        margin-bottom: 5px;
                    }
                    
                    .regression-details {
                        font-size: 0.9em;
                        color: #666;
                    }
                    
                    .regression-percentage {
                        color: #dc3545;
                        font-weight: bold;
                    }
                </style>
            </head>
            """;
    }
    
    private String generateExecutiveSummary(List<TestExecutionData> executions) {
        if (executions.isEmpty()) {
            return "<div class=\"card\"><h3>No execution data available</h3></div>";
        }
        
        TestExecutionData latest = executions.get(0);
        TestExecutionData.ExecutionSummary summary = latest.getSummary();
        
        StringBuilder html = new StringBuilder();
        html.append("    <div class=\"dashboard-grid\">\n");
        
        // Pass Rate
        html.append("        <div class=\"card metric-card\">\n");
        html.append("            <span class=\"metric-number\">").append(String.format("%.1f%%", summary.getPassRate())).append("</span>\n");
        html.append("            <span class=\"metric-label\">Current Pass Rate</span>\n");
        html.append("        </div>\n");
        
        // Total Tests
        html.append("        <div class=\"card metric-card\">\n");
        html.append("            <span class=\"metric-number\">").append(summary.getTotalScenarios()).append("</span>\n");
        html.append("            <span class=\"metric-label\">Total Scenarios</span>\n");
        html.append("        </div>\n");
        
        // Execution Time
        html.append("        <div class=\"card metric-card\">\n");
        html.append("            <span class=\"metric-number\">").append(formatDuration(summary.getTotalExecutionTime())).append("</span>\n");
        html.append("            <span class=\"metric-label\">Execution Time</span>\n");
        html.append("        </div>\n");
        
        // Failed Tests
        html.append("        <div class=\"card metric-card\">\n");
        html.append("            <span class=\"metric-number\">").append(summary.getFailed()).append("</span>\n");
        html.append("            <span class=\"metric-label\">Failed Tests</span>\n");
        html.append("        </div>\n");
        
        html.append("    </div>\n");
        
        return html.toString();
    }
    
    private String generateTrendCharts(HistoricalDataManager.TrendsData trends) {
        StringBuilder html = new StringBuilder();
        html.append("    <div class=\"dashboard-grid\">\n");
        
        // Pass Rate Trend Chart
        html.append("        <div class=\"card\">\n");
        html.append("            <h3><i class=\"fas fa-chart-line\"></i>Pass Rate Trend</h3>\n");
        html.append("            <div class=\"chart-container\">\n");
        html.append("                <canvas id=\"passRateChart\"></canvas>\n");
        html.append("            </div>\n");
        html.append("        </div>\n");
        
        // Execution Time Trend Chart
        html.append("        <div class=\"card\">\n");
        html.append("            <h3><i class=\"fas fa-clock\"></i>Execution Time Trend</h3>\n");
        html.append("            <div class=\"chart-container\">\n");
        html.append("                <canvas id=\"executionTimeChart\"></canvas>\n");
        html.append("            </div>\n");
        html.append("        </div>\n");
        
        html.append("    </div>\n");
        
        return html.toString();
    }
    
    private String generatePerformanceAnalysis(HistoricalDataManager.TrendsData trends, List<TestExecutionData> executions) {
        StringBuilder html = new StringBuilder();
        html.append("    <div class=\"dashboard-grid\">\n");
        
        // Performance Regressions
        html.append("        <div class=\"card\">\n");
        html.append("            <h3><i class=\"fas fa-exclamation-triangle\"></i>Performance Regressions</h3>\n");
        if (trends.performanceRegressions.isEmpty()) {
            html.append("            <p style=\"color: #28a745; text-align: center; padding: 20px;\">\n");
            html.append("                <i class=\"fas fa-check-circle\"></i> No performance regressions detected\n");
            html.append("            </p>\n");
        } else {
            html.append("            <div style=\"max-height: 300px; overflow-y: auto;\">\n");
            for (HistoricalDataManager.PerformanceRegression regression : trends.performanceRegressions) {
                html.append("                <div class=\"performance-regression\">\n");
                html.append("                    <div class=\"regression-name\">").append(regression.scenarioName).append("</div>\n");
                html.append("                    <div class=\"regression-details\">\n");
                html.append("                        Recent: ").append(formatDuration((long)regression.recentAverage))
                    .append(" | Historical: ").append(formatDuration((long)regression.historicalAverage))
                    .append(" | <span class=\"regression-percentage\">+")
                    .append(String.format("%.1f%%", regression.regressionPercentage)).append("</span>\n");
                html.append("                    </div>\n");
                html.append("                </div>\n");
            }
            html.append("            </div>\n");
        }
        html.append("        </div>\n");
        
        html.append("    </div>\n");
        
        return html.toString();
    }
    
    private String generateQualityMetrics(HistoricalDataManager.TrendsData trends) {
        StringBuilder html = new StringBuilder();
        html.append("    <div class=\"dashboard-grid\">\n");
        
        // Flaky Tests
        html.append("        <div class=\"card\">\n");
        html.append("            <h3><i class=\"fas fa-bug\"></i>Flaky Tests Alert</h3>\n");
        if (trends.flakyTests.isEmpty()) {
            html.append("            <p style=\"color: #28a745; text-align: center; padding: 20px;\">\n");
            html.append("                <i class=\"fas fa-check-circle\"></i> No flaky tests detected\n");
            html.append("            </p>\n");
        } else {
            html.append("            <div class=\"flaky-tests\">\n");
            for (HistoricalDataManager.FlakyTest flakyTest : trends.flakyTests) {
                html.append("                <div class=\"flaky-item\">\n");
                html.append("                    <div class=\"flaky-name\">").append(flakyTest.name).append("</div>\n");
                html.append("                    <div class=\"flaky-score\">").append(String.format("%.0f%%", flakyTest.flakyScore * 100)).append("</div>\n");
                html.append("                </div>\n");
            }
            html.append("            </div>\n");
        }
        html.append("        </div>\n");
        
        html.append("    </div>\n");
        
        return html.toString();
    }
    
    private String generateRecentExecutionsTable(List<TestExecutionData> executions) {
        StringBuilder html = new StringBuilder();
        html.append("    <div class=\"table-container\">\n");
        html.append("        <h3 style=\"padding: 20px 20px 0;\"><i class=\"fas fa-history\"></i>Recent Executions</h3>\n");
        html.append("        <table>\n");
        html.append("            <thead>\n");
        html.append("                <tr>\n");
        html.append("                    <th>Execution ID</th>\n");
        html.append("                    <th>Timestamp</th>\n");
        html.append("                    <th>Environment</th>\n");
        html.append("                    <th>Browser</th>\n");
        html.append("                    <th>Pass Rate</th>\n");
        html.append("                    <th>Duration</th>\n");
        html.append("                    <th>Status</th>\n");
        html.append("                </tr>\n");
        html.append("            </thead>\n");
        html.append("            <tbody>\n");
        
        List<TestExecutionData> recent = executions.stream().limit(10).collect(Collectors.toList());
        for (TestExecutionData execution : recent) {
            TestExecutionData.ExecutionSummary summary = execution.getSummary();
            String status = summary.getFailed() == 0 ? "passed" : "failed";
            
            html.append("                <tr>\n");
            html.append("                    <td>").append(execution.getExecutionId()).append("</td>\n");
            html.append("                    <td>").append(execution.getTimestamp().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))).append("</td>\n");
            html.append("                    <td>").append(execution.getEnvironment() != null ? execution.getEnvironment() : "N/A").append("</td>\n");
            html.append("                    <td>").append(execution.getBrowser() != null ? execution.getBrowser() : "N/A").append("</td>\n");
            html.append("                    <td>").append(String.format("%.1f%%", summary.getPassRate())).append("</td>\n");
            html.append("                    <td>").append(formatDuration(summary.getTotalExecutionTime())).append("</td>\n");
            html.append("                    <td><span class=\"status-badge status-").append(status).append("\">").append(status.toUpperCase()).append("</span></td>\n");
            html.append("                </tr>\n");
        }
        
        html.append("            </tbody>\n");
        html.append("        </table>\n");
        html.append("    </div>\n");
        
        return html.toString();
    }
    
    private String getJavaScript(HistoricalDataManager.TrendsData trends, List<TestExecutionData> executions) {
        StringBuilder js = new StringBuilder();
        js.append("    <script>\n");
        js.append("        document.addEventListener('DOMContentLoaded', function() {\n");
        
        // Pass Rate Trend Chart
        js.append("            const passRateCtx = document.getElementById('passRateChart').getContext('2d');\n");
        js.append("            new Chart(passRateCtx, {\n");
        js.append("                type: 'line',\n");
        js.append("                data: {\n");
        js.append("                    labels: [");
        for (int i = trends.passRateTrend.length - 1; i >= 0; i--) {
            js.append("'Exec ").append(trends.passRateTrend.length - i).append("'");
            if (i > 0) js.append(",");
        }
        js.append("],\n");
        js.append("                    datasets: [{\n");
        js.append("                        label: 'Pass Rate (%)',\n");
        js.append("                        data: [");
        for (int i = trends.passRateTrend.length - 1; i >= 0; i--) {
            js.append(trends.passRateTrend[i]);
            if (i > 0) js.append(",");
        }
        js.append("],\n");
        js.append("                        borderColor: '#28a745',\n");
        js.append("                        backgroundColor: 'rgba(40, 167, 69, 0.1)',\n");
        js.append("                        tension: 0.4\n");
        js.append("                    }]\n");
        js.append("                },\n");
        js.append("                options: {\n");
        js.append("                    responsive: true,\n");
        js.append("                    maintainAspectRatio: false,\n");
        js.append("                    scales: {\n");
        js.append("                        y: { beginAtZero: true, max: 100 }\n");
        js.append("                    }\n");
        js.append("                }\n");
        js.append("            });\n");
        
        // Execution Time Trend Chart
        js.append("            const timeCtx = document.getElementById('executionTimeChart').getContext('2d');\n");
        js.append("            new Chart(timeCtx, {\n");
        js.append("                type: 'bar',\n");
        js.append("                data: {\n");
        js.append("                    labels: [");
        for (int i = trends.executionTimeTrend.length - 1; i >= 0; i--) {
            js.append("'Exec ").append(trends.executionTimeTrend.length - i).append("'");
            if (i > 0) js.append(",");
        }
        js.append("],\n");
        js.append("                    datasets: [{\n");
        js.append("                        label: 'Execution Time (seconds)',\n");
        js.append("                        data: [");
        for (int i = trends.executionTimeTrend.length - 1; i >= 0; i--) {
            js.append(trends.executionTimeTrend[i] / 1000); // Convert to seconds
            if (i > 0) js.append(",");
        }
        js.append("],\n");
        js.append("                        backgroundColor: '#667eea',\n");
        js.append("                        borderColor: '#5a6fd8',\n");
        js.append("                        borderWidth: 1\n");
        js.append("                    }]\n");
        js.append("                },\n");
        js.append("                options: {\n");
        js.append("                    responsive: true,\n");
        js.append("                    maintainAspectRatio: false,\n");
        js.append("                    scales: {\n");
        js.append("                        y: { beginAtZero: true }\n");
        js.append("                    }\n");
        js.append("                }\n");
        js.append("            });\n");
        
        js.append("        });\n");
        js.append("    </script>\n");
        
        return js.toString();
    }
    
    private String formatDuration(long millis) {
        if (millis < 1000) {
            return millis + "ms";
        } else if (millis < 60000) {
            return String.format("%.1fs", millis / 1000.0);
        } else {
            long minutes = millis / 60000;
            long seconds = (millis % 60000) / 1000;
            return String.format("%dm %ds", minutes, seconds);
        }
    }
}