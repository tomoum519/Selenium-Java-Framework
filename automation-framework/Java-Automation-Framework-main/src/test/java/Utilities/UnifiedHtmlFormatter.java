package Utilities;

import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unified HTML formatter that creates a single cucumber-pretty.html for both single and multi-browser runs
 */
public class UnifiedHtmlFormatter implements ConcurrentEventListener {
    private static final Logger logger = LoggerFactory.getLogger(UnifiedHtmlFormatter.class);
    
    private static final Map<String, List<TestResult>> allTestResults = new ConcurrentHashMap<>();
    private static final Object lock = new Object();
    private static boolean isFirstRun = true;
    
    public UnifiedHtmlFormatter() {
        logger.info("🌐 UnifiedHtmlFormatter initialized for consolidated reporting");
    }
    
    @Override
    public void setEventPublisher(EventPublisher eventPublisher) {
        eventPublisher.registerHandlerFor(TestRunStarted.class, this::handleTestRunStarted);
        eventPublisher.registerHandlerFor(TestCaseFinished.class, this::handleTestCaseFinished);
        eventPublisher.registerHandlerFor(TestRunFinished.class, this::handleTestRunFinished);
    }
    
    private void handleTestRunStarted(TestRunStarted event) {
        String currentBrowser = determineBrowserName();
        synchronized (lock) {
            if (isFirstRun) {
                allTestResults.clear();
                isFirstRun = false;
                logger.info("📊 Starting unified HTML report generation (first browser: {})", currentBrowser);
            } else {
                logger.info("📊 Adding to unified HTML report (browser: {})", currentBrowser);
            }
            allTestResults.putIfAbsent(currentBrowser, new ArrayList<>());
        }
    }
    
    private void handleTestCaseFinished(TestCaseFinished event) {
        String currentBrowser = determineBrowserName();
        String testName = event.getTestCase().getName();
        String status = event.getResult().getStatus().name();
        long duration = event.getResult().getDuration().toNanos();
        String errorMessage = event.getResult().getError() != null ? 
            event.getResult().getError().getMessage() : null;
        
        TestResult result = new TestResult(testName, status, duration, currentBrowser, errorMessage);
        
        synchronized (lock) {
            allTestResults.computeIfAbsent(currentBrowser, k -> new ArrayList<>()).add(result);
        }
        
        logger.debug("📝 Test recorded in unified report: {} - {} ({})", testName, status, currentBrowser);
    }
    
    private void handleTestRunFinished(TestRunFinished event) {
        try {
            generateUnifiedHtmlReport();
            logger.info("✅ Unified HTML report generated: target/cucumberReports/cucumber-pretty.html");
        } catch (Exception e) {
            logger.error("❌ Failed to generate unified HTML report: {}", e.getMessage());
        }
    }
    
    private String determineBrowserName() {
        String browser = System.getProperty("current.browser");
        if (browser != null && !browser.equals("unknown")) {
            return browser;
        }
        
        browser = System.getProperty("browser");
        if (browser != null) {
            return browser;
        }
        
        String chromeDriver = System.getProperty("webdriver.chrome.driver");
        String firefoxDriver = System.getProperty("webdriver.gecko.driver");
        
        if (chromeDriver != null) {
            return "chrome";
        } else if (firefoxDriver != null) {
            return "firefox";
        }
        
        return "chrome";
    }
    
    private void generateUnifiedHtmlReport() throws IOException {
        String reportDir = "target/cucumberReports";
        Files.createDirectories(Paths.get(reportDir));
        
        String reportPath = reportDir + "/cucumber-pretty.html";
        
        synchronized (lock) {
            if (allTestResults.isEmpty()) {
                logger.warn("⚠️ No test results found for unified report generation");
                return;
            }
            
            String htmlContent = generateUnifiedHtmlContent();
            
            try (FileWriter writer = new FileWriter(reportPath)) {
                writer.write(htmlContent);
            }
            
            logger.info("📄 Unified HTML report written to: {}", reportPath);
        }
    }
    
    private String generateUnifiedHtmlContent() {
        StringBuilder html = new StringBuilder();
        
        // Calculate overall statistics
        int totalTests = 0;
        int passedTests = 0;
        int failedTests = 0;
        Set<String> browsers = allTestResults.keySet();
        
        for (List<TestResult> results : allTestResults.values()) {
            totalTests += results.size();
            passedTests += (int) results.stream().filter(r -> "PASSED".equals(r.status)).count();
        }
        failedTests = totalTests - passedTests;
        double passRate = totalTests > 0 ? (double) passedTests / totalTests * 100 : 0;
        
        // Determine report type
        String reportType = browsers.size() > 1 ? "Multi-Browser" : "Single Browser";
        String browserList = String.join(", ", browsers).toUpperCase();
        
        html.append("<!DOCTYPE html>\n")
           .append("<html lang='en'>\n")
           .append("<head>\n")
           .append("    <meta charset='UTF-8'>\n")
           .append("    <meta name='viewport' content='width=device-width, initial-scale=1.0'>\n")
           .append("    <title>").append(reportType).append(" Test Report</title>\n")
           .append("    <style>\n")
           .append("        body { font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; margin: 0; padding: 20px; background: #f5f5f5; }\n")
           .append("        .container { max-width: 1200px; margin: 0 auto; background: white; border-radius: 10px; box-shadow: 0 5px 15px rgba(0,0,0,0.1); overflow: hidden; }\n")
           .append("        .header { background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; padding: 30px; text-align: center; }\n")
           .append("        .header h1 { margin: 0; font-size: 2.5em; }\n")
           .append("        .header p { margin: 10px 0 0 0; opacity: 0.9; }\n")
           .append("        .stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 20px; padding: 30px; }\n")
           .append("        .stat-card { background: #f8f9fa; border-radius: 8px; padding: 20px; text-align: center; }\n")
           .append("        .stat-number { font-size: 2em; font-weight: bold; color: #2c3e50; }\n")
           .append("        .stat-label { color: #7f8c8d; margin-top: 5px; }\n")
           .append("        .browser-section { margin: 20px; }\n")
           .append("        .browser-title { background: #2c3e50; color: white; padding: 15px; margin-bottom: 0; font-size: 1.2em; }\n")
           .append("        .tests-table { width: 100%; border-collapse: collapse; margin-bottom: 30px; }\n")
           .append("        .tests-table th { background: #34495e; color: white; padding: 15px; text-align: left; }\n")
           .append("        .tests-table td { padding: 15px; border-bottom: 1px solid #dee2e6; }\n")
           .append("        .status-passed { color: #28a745; font-weight: bold; }\n")
           .append("        .status-failed { color: #dc3545; font-weight: bold; }\n")
           .append("        .browser-icon { margin-right: 8px; }\n")
           .append("        .error-details { font-size: 0.8em; color: #6c757d; max-width: 300px; word-wrap: break-word; }\n")
           .append("        .footer { background: #2c3e50; color: white; padding: 20px; text-align: center; }\n")
           .append("    </style>\n")
           .append("</head>\n")
           .append("<body>\n")
           .append("    <div class='container'>\n")
           .append("        <div class='header'>\n")
           .append("            <h1>").append(getReportIcon(browsers)).append(" ").append(reportType).append(" Test Report</h1>\n")
           .append("            <p>Browsers: ").append(browserList).append(" | Generated on ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date())).append("</p>\n")
           .append("        </div>\n")
           .append("        <div class='stats'>\n")
           .append("            <div class='stat-card'>\n")
           .append("                <div class='stat-number'>").append(totalTests).append("</div>\n")
           .append("                <div class='stat-label'>Total Tests</div>\n")
           .append("            </div>\n")
           .append("            <div class='stat-card'>\n")
           .append("                <div class='stat-number'>").append(passedTests).append("</div>\n")
           .append("                <div class='stat-label'>Passed</div>\n")
           .append("            </div>\n")
           .append("            <div class='stat-card'>\n")
           .append("                <div class='stat-number'>").append(failedTests).append("</div>\n")
           .append("                <div class='stat-label'>Failed</div>\n")
           .append("            </div>\n")
           .append("            <div class='stat-card'>\n")
           .append("                <div class='stat-number'>").append(String.format("%.1f%%", passRate)).append("</div>\n")
           .append("                <div class='stat-label'>Pass Rate</div>\n")
           .append("            </div>\n")
           .append("            <div class='stat-card'>\n")
           .append("                <div class='stat-number'>").append(browsers.size()).append("</div>\n")
           .append("                <div class='stat-label'>Browser").append(browsers.size() > 1 ? "s" : "").append("</div>\n")
           .append("            </div>\n")
           .append("        </div>\n");
        
        // Generate browser sections
        for (Map.Entry<String, List<TestResult>> entry : allTestResults.entrySet()) {
            String browser = entry.getKey();
            List<TestResult> results = entry.getValue();
            
            if (results.isEmpty()) continue;
            
            html.append("        <div class='browser-section'>\n")
               .append("            <h2 class='browser-title'>").append(getBrowserIcon(browser)).append(" ").append(browser.toUpperCase()).append(" Browser Results</h2>\n")
               .append("            <table class='tests-table'>\n")
               .append("                <thead>\n")
               .append("                    <tr><th>Test Name</th><th>Status</th><th>Duration (ms)</th><th>Error Details</th></tr>\n")
               .append("                </thead>\n")
               .append("                <tbody>\n");
            
            for (TestResult result : results) {
                String statusClass = "PASSED".equals(result.status) ? "status-passed" : "status-failed";
                long durationMs = result.duration / 1_000_000;
                String errorCell = result.errorMessage != null ? 
                    "<div class='error-details'>" + escapeHtml(result.errorMessage) + "</div>" : "";
                
                html.append("                    <tr>\n")
                   .append("                        <td>").append(escapeHtml(result.testName)).append("</td>\n")
                   .append("                        <td class='").append(statusClass).append("'>").append(result.status).append("</td>\n")
                   .append("                        <td>").append(durationMs).append("</td>\n")
                   .append("                        <td>").append(errorCell).append("</td>\n")
                   .append("                    </tr>\n");
            }
            
            html.append("                </tbody>\n")
               .append("            </table>\n")
               .append("        </div>\n");
        }
        
        html.append("        <div class='footer'>\n")
           .append("            <p>🤖 Generated by Claude Code Multi-Browser Framework</p>\n")
           .append("            <p>").append(reportType).append(" Execution | Smart Retry: Enabled</p>\n")
           .append("        </div>\n")
           .append("    </div>\n")
           .append("</body>\n")
           .append("</html>");
        
        return html.toString();
    }
    
    private String getBrowserIcon(String browser) {
        switch (browser.toLowerCase()) {
            case "chrome": return "🟢";
            case "firefox": return "🟠";
            case "edge": return "🔵";
            case "safari": return "⚪";
            default: return "🌐";
        }
    }
    
    private String getReportIcon(Set<String> browsers) {
        if (browsers.size() > 1) {
            return "🌈"; // Multi-browser
        } else {
            return getBrowserIcon(browsers.iterator().next());
        }
    }
    
    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                  .replace("<", "&lt;")
                  .replace(">", "&gt;")
                  .replace("\"", "&quot;")
                  .replace("'", "&#39;");
    }
    
    private static class TestResult {
        String testName;
        String status;
        long duration;
        String browser;
        String errorMessage;
        
        TestResult(String testName, String status, long duration, String browser, String errorMessage) {
            this.testName = testName;
            this.status = status;
            this.duration = duration;
            this.browser = browser;
            this.errorMessage = errorMessage;
        }
    }
}