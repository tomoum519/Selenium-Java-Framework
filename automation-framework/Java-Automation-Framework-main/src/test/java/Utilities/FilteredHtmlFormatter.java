package Utilities;

import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.URI;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.apache.commons.io.FileUtils;
import Test.TestBase;

/**
 * Custom HTML formatter that only shows final results, filtering out retry attempts.
 * Generates a clean HTML report with final outcomes only.
 */
public class FilteredHtmlFormatter implements ConcurrentEventListener {
    
    private static final Logger logger = LoggerFactory.getLogger(FilteredHtmlFormatter.class);
    private static final int MAX_RETRY_COUNT = 1;
    
    private final Writer out;
    private final Map<String, ScenarioTracker> scenarios = new ConcurrentHashMap<>();
    private final List<FinalScenarioResult> finalResults = new ArrayList<>();
    private final Map<String, List<StepInfo>> scenarioSteps = new ConcurrentHashMap<>();
    private final Map<String, String> currentScenarioKey = new ConcurrentHashMap<>();
    private final Map<String, List<String>> featureStepTexts = new ConcurrentHashMap<>();
    private final Map<String, Integer> scenarioStepCounters = new ConcurrentHashMap<>();
    
    private long testRunStartTime;
    private String featureName = "";
    private String featureDescription = "";
    private HistoricalDataManager historicalDataManager;
    private TestExecutionData currentExecutionData;
    
    public FilteredHtmlFormatter(String filePath) throws IOException {
        File file = new File(filePath);
        // Create parent directories if they don't exist
        if (file.getParentFile() != null) {
            file.getParentFile().mkdirs();
        }
        this.out = new FileWriter(file);
        this.historicalDataManager = new HistoricalDataManager();
        this.currentExecutionData = new TestExecutionData();
        logger.info("FilteredHtmlFormatter initialized, will write to: {}", filePath);
    }

    @Override
    public void setEventPublisher(EventPublisher publisher) {
        publisher.registerHandlerFor(TestRunStarted.class, this::handleTestRunStarted);
        publisher.registerHandlerFor(TestCaseStarted.class, this::handleTestCaseStarted);
        publisher.registerHandlerFor(TestCaseFinished.class, this::handleTestCaseFinished);
        publisher.registerHandlerFor(TestRunFinished.class, this::handleTestRunFinished);
        
        // Step tracking
        publisher.registerHandlerFor(TestStepStarted.class, this::handleTestStepStarted);
        publisher.registerHandlerFor(TestStepFinished.class, this::handleTestStepFinished);
        
        // Capture feature information and step texts
        publisher.registerHandlerFor(TestSourceRead.class, event -> {
            String featureUri = event.getUri().toString();
            String source = event.getSource();
            
            if (source.contains("Feature:")) {
                String[] lines = source.split("\n");
                List<String> stepTexts = new ArrayList<>();
                
                for (String line : lines) {
                    String trimmedLine = line.trim();
                    
                    // Extract feature name
                    if (trimmedLine.startsWith("Feature:")) {
                        featureName = trimmedLine.replace("Feature:", "").trim();
                    }
                    
                    // Extract Gherkin steps (Given, When, Then, And, But)
                    if (trimmedLine.matches("^(Given|When|Then|And|But)\\s+.*")) {
                        String stepText = trimmedLine;
                        // Remove quotes around parameters for cleaner display
                        stepText = stepText.replaceAll("\"([^\"]+)\"", "$1");
                        stepTexts.add(stepText);
                    }
                }
                
                if (!stepTexts.isEmpty()) {
                    featureStepTexts.put(featureUri, stepTexts);
                    logger.debug("HTML: Extracted {} Gherkin steps from feature: {}", stepTexts.size(), featureUri);
                    logger.debug("HTML: Extracted steps: {}", stepTexts);
                }
            }
        });
    }
    
    private void handleTestRunStarted(TestRunStarted event) {
        testRunStartTime = System.currentTimeMillis();
        logger.info("Test run started for HTML report generation");
    }
    
    private void handleTestCaseStarted(TestCaseStarted event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        ScenarioTracker tracker = scenarios.computeIfAbsent(scenarioKey, k -> new ScenarioTracker());
        
        tracker.name = event.getTestCase().getName();
        tracker.attemptCount++;
        tracker.startTime = System.currentTimeMillis();
        tracker.tags = event.getTestCase().getTags();
        
        // Initialize steps list for this scenario attempt
        String stepKey = scenarioKey + "_attempt_" + tracker.attemptCount;
        scenarioSteps.put(stepKey, new ArrayList<>());
        currentScenarioKey.put(Thread.currentThread().getName(), stepKey);
        
        // Reset step counter for this scenario attempt
        scenarioStepCounters.put(stepKey, 0);
        
        logger.debug("HTML: Scenario started: {} (attempt {})", tracker.name, tracker.attemptCount);
    }
    
    private void handleTestCaseFinished(TestCaseFinished event) {
        String scenarioKey = getScenarioKey(event.getTestCase());
        ScenarioTracker tracker = scenarios.get(scenarioKey);
        
        if (tracker == null) {
            logger.warn("HTML: No tracker found for scenario: {}", event.getTestCase().getName());
            return;
        }
        
        Result result = event.getResult();
        Status status = result.getStatus();
        long endTime = System.currentTimeMillis();
        long duration = endTime - tracker.startTime;
        
        // Update tracker with latest result
        tracker.latestResult = result;
        tracker.latestStatus = status;
        tracker.duration = duration;
        
        boolean shouldRecord = false;
        
        if (status == Status.PASSED) {
            shouldRecord = true;
            logger.info("HTML: Recording PASSED result for: {} (attempt {})", tracker.name, tracker.attemptCount);
        } else if (status == Status.FAILED) {
            // Always record the final result, whether it's a failure after retries or a definitive failure
            shouldRecord = true;
            logger.info("HTML: Recording FAILED result for: {} (attempt {})", tracker.name, tracker.attemptCount);
        } else {
            shouldRecord = true;
            logger.info("HTML: Recording {} result for: {} (attempt {})", status, tracker.name, tracker.attemptCount);
        }
        
        if (shouldRecord) {
            FinalScenarioResult finalResult = new FinalScenarioResult();
            finalResult.name = tracker.name;
            finalResult.status = status;
            finalResult.duration = duration;
            finalResult.executionCount = tracker.attemptCount;
            finalResult.tags = tracker.tags;
            
            if (result.getError() != null) {
                finalResult.errorMessage = result.getError().getMessage();
                finalResult.stackTrace = getStackTrace(result.getError());
            }
            
            // Add steps for this final result
            String stepKey = scenarioKey + "_attempt_" + tracker.attemptCount;
            List<StepInfo> steps = scenarioSteps.get(stepKey);
            if (steps != null) {
                finalResult.steps = new ArrayList<>(steps);
            }
            
            // Remove any previous result for this scenario and add the final one
            finalResults.removeIf(r -> r.name.equals(finalResult.name));
            finalResults.add(finalResult);
            
            logger.info("HTML: Added final result: {} -> {} (attempts: {}, steps: {})", 
                finalResult.name, finalResult.status, finalResult.executionCount, finalResult.steps.size());
        }
        
        // Clean up step tracking for this attempt
        String stepKey = scenarioKey + "_attempt_" + tracker.attemptCount;
        if (!shouldRecord) {
            scenarioSteps.remove(stepKey);
        }
    }
    
    private void handleTestRunFinished(TestRunFinished event) {
        try {
            long totalTime = System.currentTimeMillis() - testRunStartTime;
            
            // Sort results by name for consistent output
            finalResults.sort(Comparator.comparing(r -> r.name));
            
            // Generate HTML report
            generateHtmlReport(totalTime);
            
            logger.info("HTML: Generated HTML report with {} final results (filtered retry attempts)", finalResults.size());
            
            // Log statistics
            long passedCount = finalResults.stream().mapToLong(r -> r.status == Status.PASSED ? 1 : 0).sum();
            long failedCount = finalResults.stream().mapToLong(r -> r.status == Status.FAILED ? 1 : 0).sum();
            long retriedCount = finalResults.stream().mapToLong(r -> r.executionCount > 1 ? 1 : 0).sum();
            
            logger.info("HTML: Final summary: {} passed, {} failed, {} had retries", 
                passedCount, failedCount, retriedCount);
            
            // Save execution data for historical analysis
            saveExecutionData(totalTime, passedCount, failedCount, retriedCount);
            
            // Generate enhanced dashboard
            DashboardPostProcessor.generateDashboard();
            
        } catch (IOException e) {
            logger.error("Failed to generate filtered HTML report", e);
        } finally {
            try {
                out.close();
            } catch (IOException e) {
                logger.error("Failed to close HTML writer", e);
            }
        }
    }
    
    private void generateHtmlReport(long totalTime) throws IOException {
        long passedCount = finalResults.stream().mapToLong(r -> r.status == Status.PASSED ? 1 : 0).sum();
        long failedCount = finalResults.stream().mapToLong(r -> r.status == Status.FAILED ? 1 : 0).sum();
        long skippedCount = finalResults.stream().mapToLong(r -> r.status == Status.SKIPPED ? 1 : 0).sum();
        long totalCount = finalResults.size();
        long retriedCount = finalResults.stream().mapToLong(r -> r.executionCount > 1 ? 1 : 0).sum();
        
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        String timestamp = dateFormat.format(new Date());
        
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n");
        html.append("<html lang=\"en\">\n");
        html.append("<head>\n");
        html.append("    <meta charset=\"UTF-8\">\n");
        html.append("    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
        html.append("    <title>Cucumber Test Report (Final Results Only)</title>\n");
        html.append("    <script src=\"https://cdn.jsdelivr.net/npm/chart.js\"></script>\n");
        html.append("    <style>\n");
        html.append(getCssStyles());
        html.append("    </style>\n");
        html.append("</head>\n");
        html.append("<body>\n");
        
        // Header
        html.append("    <div class=\"header\">\n");
        html.append("        <h1>Cucumber Test Report</h1>\n");
        html.append("        <p class=\"subtitle\">Final Results Only (Retry Attempts Filtered)</p>\n");
        html.append("        <p class=\"timestamp\">Generated: ").append(timestamp).append("</p>\n");
        html.append("    </div>\n");
        
        // Summary
        html.append("    <div class=\"summary\">\n");
        html.append("        <h2>Summary</h2>\n");
        
        // Filter controls
        html.append("        <div class=\"filter-controls\">\n");
        html.append("            <h3>Filters</h3>\n");
        html.append("            <div class=\"filter-buttons\">\n");
        html.append("                <button class=\"filter-btn active\" data-filter=\"all\">All (").append(totalCount).append(")</button>\n");
        html.append("                <button class=\"filter-btn\" data-filter=\"passed\">Passed (").append(passedCount).append(")</button>\n");
        html.append("                <button class=\"filter-btn\" data-filter=\"failed\">Failed (").append(failedCount).append(")</button>\n");
        if (skippedCount > 0) {
            html.append("                <button class=\"filter-btn\" data-filter=\"skipped\">Skipped (").append(skippedCount).append(")</button>\n");
        }
        if (retriedCount > 0) {
            html.append("                <button class=\"filter-btn\" data-filter=\"retried\">Retried (").append(retriedCount).append(")</button>\n");
        }
        html.append("            </div>\n");
        html.append("        </div>\n");
        html.append("        <div class=\"stats\">\n");
        html.append("            <div class=\"stat-item\">\n");
        html.append("                <span class=\"stat-number\">").append(totalCount).append("</span>\n");
        html.append("                <span class=\"stat-label\">Total Scenarios</span>\n");
        html.append("            </div>\n");
        html.append("            <div class=\"stat-item passed\">\n");
        html.append("                <span class=\"stat-number\">").append(passedCount).append("</span>\n");
        html.append("                <span class=\"stat-label\">Passed</span>\n");
        html.append("            </div>\n");
        html.append("            <div class=\"stat-item failed\">\n");
        html.append("                <span class=\"stat-number\">").append(failedCount).append("</span>\n");
        html.append("                <span class=\"stat-label\">Failed</span>\n");
        html.append("            </div>\n");
        html.append("            <div class=\"stat-item skipped\">\n");
        html.append("                <span class=\"stat-number\">").append(skippedCount).append("</span>\n");
        html.append("                <span class=\"stat-label\">Skipped</span>\n");
        html.append("            </div>\n");
        html.append("            <div class=\"stat-item retried\">\n");
        html.append("                <span class=\"stat-number\">").append(retriedCount).append("</span>\n");
        html.append("                <span class=\"stat-label\">Retried</span>\n");
        html.append("            </div>\n");
        html.append("        </div>\n");
        html.append("        <div class=\"chart-container\">\n");
        html.append("            <h3>Test Results Distribution</h3>\n");
        html.append("            <div class=\"chart-wrapper\">\n");
        html.append("                <canvas id=\"resultsChart\" width=\"400\" height=\"400\"></canvas>\n");
        html.append("            </div>\n");
        html.append("        </div>\n");
        html.append("        <div class=\"execution-time\">\n");
        html.append("            <strong>Total Execution Time: ").append(formatDuration(totalTime)).append("</strong>\n");
        html.append("        </div>\n");
        html.append("    </div>\n");
        
        // Feature section
        html.append("    <div class=\"feature\">\n");
        html.append("        <h2>Feature: ").append(featureName.isEmpty() ? "Test Scenarios" : featureName).append("</h2>\n");
        
        // Scenarios
        for (FinalScenarioResult result : finalResults) {
            html.append("        <div class=\"scenario ").append(result.status.toString().toLowerCase()).append("\">\n");
            html.append("            <div class=\"scenario-header\">\n");
            html.append("                <h3>").append(result.name).append("</h3>\n");
            html.append("                <div class=\"scenario-meta\">\n");
            html.append("                    <span class=\"status ").append(result.status.toString().toLowerCase()).append("\">");
            html.append(result.status.toString().toUpperCase()).append("</span>\n");
            html.append("                    <span class=\"duration\">").append(formatDuration(result.duration)).append("</span>\n");
            if (result.executionCount > 1) {
                html.append("                    <span class=\"retry-count\">Attempts: ").append(result.executionCount).append("</span>\n");
            }
            html.append("                </div>\n");
            html.append("            </div>\n");
            
            // Tags
            if (!result.tags.isEmpty()) {
                html.append("            <div class=\"tags\">\n");
                for (String tag : result.tags) {
                    html.append("                <span class=\"tag\">").append(tag).append("</span>\n");
                }
                html.append("            </div>\n");
            }
            
            // Steps details
            if (!result.steps.isEmpty()) {
                html.append("            <div class=\"steps-section\">\n");
                html.append("                <h4>Scenario Steps:</h4>\n");
                html.append("                <div class=\"steps\">\n");
                
                for (StepInfo step : result.steps) {
                    html.append("                    <div class=\"step ").append(step.status.toString().toLowerCase()).append("\">\n");
                    html.append("                        <div class=\"step-header\">\n");
                    html.append("                            <span class=\"step-keyword\">").append(escapeHtml(step.keyword)).append("</span>\n");
                    html.append("                            <span class=\"step-text\">").append(escapeHtml(step.name)).append("</span>\n");
                    html.append("                            <div class=\"step-meta\">\n");
                    html.append("                                <span class=\"step-status ").append(step.status.toString().toLowerCase()).append("\">\n");
                    html.append("                                    ").append(step.status.toString().toUpperCase()).append("\n");
                    html.append("                                </span>\n");
                    html.append("                                <span class=\"step-duration\">").append(formatDuration(step.duration)).append("</span>\n");
                    html.append("                            </div>\n");
                    html.append("                        </div>\n");
                    
                    // Show screenshot if available
                    if (step.screenshotPath != null && !step.screenshotPath.isEmpty()) {
                        html.append("                        <div class=\"step-screenshot\">\n");
                        html.append("                            <details>\n");
                        html.append("                                <summary>📷 Screenshot</summary>\n");
                        html.append("                                <img src=\"").append(step.screenshotPath).append("\" alt=\"Step Screenshot\" class=\"screenshot-img\"/>\n");
                        html.append("                            </details>\n");
                        html.append("                        </div>\n");
                    }
                    
                    // Show error for failed steps
                    if (step.status == Status.FAILED && step.errorMessage != null) {
                        html.append("                        <div class=\"step-error\">\n");
                        html.append("                            <div class=\"step-error-message\">").append(formatErrorMessage(step.errorMessage)).append("</div>\n");
                        html.append("                        </div>\n");
                    }
                    
                    html.append("                    </div>\n");
                }
                
                html.append("                </div>\n");
                html.append("            </div>\n");
            }
            
            // Error details for failed scenarios
            if (result.status == Status.FAILED && result.errorMessage != null) {
                html.append("            <div class=\"error-details\">\n");
                html.append("                <h4>Error Details:</h4>\n");
                html.append("                <div class=\"error-message\">").append(formatErrorMessage(result.errorMessage)).append("</div>\n");
                if (result.stackTrace != null) {
                    html.append("                <details>\n");
                    html.append("                    <summary>Stack Trace</summary>\n");
                    html.append("                    <pre class=\"stack-trace\">").append(escapeHtml(result.stackTrace)).append("</pre>\n");
                    html.append("                </details>\n");
                }
                html.append("            </div>\n");
            }
            
            html.append("        </div>\n");
        }
        
        html.append("    </div>\n");
        
        // Add modal for screenshot viewing
        html.append("    <div id=\"screenshotModal\" class=\"screenshot-modal\">\n");
        html.append("        <span class=\"close-modal\">&times;</span>\n");
        html.append("        <img id=\"modalImg\">\n");
        html.append("    </div>\n");
        
        // Add JavaScript for screenshot and filtering functionality
        html.append("    <script>\n");
        html.append("        document.addEventListener('DOMContentLoaded', function() {\n");
        html.append("            // Create pie chart\n");
        html.append("            const ctx = document.getElementById('resultsChart').getContext('2d');\n");
        html.append("            const resultsChart = new Chart(ctx, {\n");
        html.append("                type: 'pie',\n");
        html.append("                data: {\n");
        html.append("                    labels: ['Passed', 'Failed', 'Skipped'],\n");
        html.append("                    datasets: [{\n");
        html.append("                        data: [").append(passedCount).append(", ").append(failedCount).append(", ").append(skippedCount).append("],\n");
        html.append("                        backgroundColor: [\n");
        html.append("                            '#28a745',  // Green for passed\n");
        html.append("                            '#dc3545',  // Red for failed\n");
        html.append("                            '#ffc107'   // Yellow for skipped\n");
        html.append("                        ],\n");
        html.append("                        borderColor: [\n");
        html.append("                            '#1e7e34',\n");
        html.append("                            '#c82333',\n");
        html.append("                            '#e0a800'\n");
        html.append("                        ],\n");
        html.append("                        borderWidth: 2\n");
        html.append("                    }]\n");
        html.append("                },\n");
        html.append("                options: {\n");
        html.append("                    responsive: true,\n");
        html.append("                    maintainAspectRatio: false,\n");
        html.append("                    plugins: {\n");
        html.append("                        legend: {\n");
        html.append("                            position: 'bottom',\n");
        html.append("                            labels: {\n");
        html.append("                                padding: 20,\n");
        html.append("                                font: {\n");
        html.append("                                    size: 14\n");
        html.append("                                }\n");
        html.append("                            }\n");
        html.append("                        },\n");
        html.append("                        tooltip: {\n");
        html.append("                            callbacks: {\n");
        html.append("                                label: function(context) {\n");
        html.append("                                    const total = context.dataset.data.reduce((a, b) => a + b, 0);\n");
        html.append("                                    const percentage = Math.round((context.parsed * 100 / total) * 100) / 100;\n");
        html.append("                                    return context.label + ': ' + context.parsed + ' (' + percentage + '%)';\n");
        html.append("                                }\n");
        html.append("                            }\n");
        html.append("                        }\n");
        html.append("                    },\n");
        html.append("                    animation: {\n");
        html.append("                        animateRotate: true,\n");
        html.append("                        duration: 2000\n");
        html.append("                    }\n");
        html.append("                }\n");
        html.append("            });\n");
        html.append("            \n");
        html.append("            // Screenshot modal functionality\n");
        html.append("            const modal = document.getElementById('screenshotModal');\n");
        html.append("            const modalImg = document.getElementById('modalImg');\n");
        html.append("            const closeBtn = document.getElementsByClassName('close-modal')[0];\n");
        html.append("            \n");
        html.append("            // Add click event to all screenshot images\n");
        html.append("            document.querySelectorAll('.screenshot-img').forEach(function(img) {\n");
        html.append("                img.addEventListener('click', function() {\n");
        html.append("                    modal.style.display = 'block';\n");
        html.append("                    modalImg.src = this.src;\n");
        html.append("                });\n");
        html.append("            });\n");
        html.append("            \n");
        html.append("            // Close modal when clicking the close button\n");
        html.append("            if (closeBtn) {\n");
        html.append("                closeBtn.addEventListener('click', function() {\n");
        html.append("                    modal.style.display = 'none';\n");
        html.append("                });\n");
        html.append("            }\n");
        html.append("            \n");
        html.append("            // Close modal when clicking outside the image\n");
        html.append("            if (modal) {\n");
        html.append("                modal.addEventListener('click', function(event) {\n");
        html.append("                    if (event.target === modal) {\n");
        html.append("                        modal.style.display = 'none';\n");
        html.append("                    }\n");
        html.append("                });\n");
        html.append("            }\n");
        html.append("            \n");
        html.append("            // Filter functionality\n");
        html.append("            const filterBtns = document.querySelectorAll('.filter-btn');\n");
        html.append("            const scenarios = document.querySelectorAll('.scenario');\n");
        html.append("            \n");
        html.append("            filterBtns.forEach(function(btn) {\n");
        html.append("                btn.addEventListener('click', function() {\n");
        html.append("                    const filter = this.dataset.filter;\n");
        html.append("                    \n");
        html.append("                    // Remove active class from all buttons\n");
        html.append("                    filterBtns.forEach(function(b) {\n");
        html.append("                        b.classList.remove('active');\n");
        html.append("                    });\n");
        html.append("                    \n");
        html.append("                    // Add active class to clicked button\n");
        html.append("                    this.classList.add('active');\n");
        html.append("                    \n");
        html.append("                    // Filter scenarios\n");
        html.append("                    scenarios.forEach(function(scenario) {\n");
        html.append("                        if (filter === 'all') {\n");
        html.append("                            scenario.classList.remove('hidden');\n");
        html.append("                        } else if (filter === 'retried') {\n");
        html.append("                            // Show scenarios that have retry count\n");
        html.append("                            const retryCount = scenario.querySelector('.retry-count');\n");
        html.append("                            if (retryCount) {\n");
        html.append("                                scenario.classList.remove('hidden');\n");
        html.append("                            } else {\n");
        html.append("                                scenario.classList.add('hidden');\n");
        html.append("                            }\n");
        html.append("                        } else {\n");
        html.append("                            // Filter by scenario status\n");
        html.append("                            if (scenario.classList.contains(filter)) {\n");
        html.append("                                scenario.classList.remove('hidden');\n");
        html.append("                            } else {\n");
        html.append("                                scenario.classList.add('hidden');\n");
        html.append("                            }\n");
        html.append("                        }\n");
        html.append("                    });\n");
        html.append("                    \n");
        html.append("                    // Update visible scenario count\n");
        html.append("                    updateVisibleCount();\n");
        html.append("                });\n");
        html.append("            });\n");
        html.append("            \n");
        html.append("            // Function to update visible scenario count\n");
        html.append("            function updateVisibleCount() {\n");
        html.append("                const visibleScenarios = document.querySelectorAll('.scenario:not(.hidden)');\n");
        html.append("                const countDisplay = document.querySelector('.visible-count');\n");
        html.append("                if (countDisplay) {\n");
        html.append("                    countDisplay.textContent = 'Showing ' + visibleScenarios.length + ' scenarios';\n");
        html.append("                }\n");
        html.append("            }\n");
        html.append("            \n");
        html.append("            // Add visible count display\n");
        html.append("            const filterControls = document.querySelector('.filter-controls');\n");
        html.append("            if (filterControls) {\n");
        html.append("                const countDiv = document.createElement('div');\n");
        html.append("                countDiv.className = 'visible-count';\n");
        html.append("                countDiv.style.marginTop = '10px';\n");
        html.append("                countDiv.style.fontSize = '0.9em';\n");
        html.append("                countDiv.style.color = '#6c757d';\n");
        html.append("                countDiv.style.fontWeight = '500';\n");
        html.append("                filterControls.appendChild(countDiv);\n");
        html.append("                updateVisibleCount();\n");
        html.append("            }\n");
        html.append("        });\n");
        html.append("    </script>\n");
        html.append("</body>\n");
        html.append("</html>\n");
        
        out.write(html.toString());
        out.flush();
    }
    
    private String getCssStyles() {
        return """
            body {
                font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif;
                margin: 0;
                padding: 20px;
                background-color: #f5f5f5;
                line-height: 1.6;
            }
            
            .header {
                background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
                color: white;
                padding: 30px;
                border-radius: 10px;
                text-align: center;
                margin-bottom: 30px;
                box-shadow: 0 4px 6px rgba(0, 0, 0, 0.1);
            }
            
            .header h1 {
                margin: 0 0 10px 0;
                font-size: 2.5em;
                font-weight: 300;
            }
            
            .subtitle {
                font-size: 1.2em;
                opacity: 0.9;
                margin: 10px 0;
            }
            
            .timestamp {
                font-size: 0.9em;
                opacity: 0.8;
                margin: 0;
            }
            
            .summary {
                background: white;
                padding: 25px;
                border-radius: 10px;
                margin-bottom: 30px;
                box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
            }
            
            .summary h2 {
                margin-top: 0;
                color: #333;
                border-bottom: 2px solid #eee;
                padding-bottom: 10px;
            }
            
            .stats {
                display: flex;
                flex-wrap: wrap;
                gap: 20px;
                margin: 20px 0;
            }
            
            .stat-item {
                flex: 1;
                min-width: 120px;
                text-align: center;
                padding: 20px;
                border-radius: 8px;
                background-color: #f8f9fa;
                border-left: 4px solid #ddd;
            }
            
            .stat-item.passed { border-left-color: #28a745; }
            .stat-item.failed { border-left-color: #dc3545; }
            .stat-item.skipped { border-left-color: #ffc107; }
            .stat-item.retried { border-left-color: #17a2b8; }
            
            .stat-number {
                display: block;
                font-size: 2em;
                font-weight: bold;
                color: #333;
            }
            
            .stat-label {
                display: block;
                font-size: 0.9em;
                color: #666;
                margin-top: 5px;
            }
            
            .chart-container {
                margin: 25px 0;
                text-align: center;
            }
            
            .chart-container h3 {
                margin-bottom: 20px;
                color: #495057;
                font-size: 1.4em;
            }
            
            .chart-wrapper {
                display: inline-block;
                background: white;
                padding: 20px;
                border-radius: 10px;
                box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
                max-width: 400px;
                width: 100%;
            }
            
            .execution-time {
                text-align: center;
                padding: 15px;
                background-color: #e9ecef;
                border-radius: 5px;
                margin-top: 20px;
            }
            
            .filter-controls {
                margin-bottom: 25px;
                padding: 20px;
                background-color: #f8f9fa;
                border-radius: 8px;
                border: 1px solid #e9ecef;
            }
            
            .filter-controls h3 {
                margin: 0 0 15px 0;
                color: #495057;
                font-size: 1.1em;
            }
            
            .filter-buttons {
                display: flex;
                gap: 10px;
                flex-wrap: wrap;
            }
            
            .filter-btn {
                padding: 8px 16px;
                border: 2px solid #dee2e6;
                background-color: white;
                color: #495057;
                border-radius: 20px;
                cursor: pointer;
                font-size: 0.9em;
                font-weight: 500;
                transition: all 0.3s ease;
                outline: none;
            }
            
            .filter-btn:hover {
                border-color: #007bff;
                color: #007bff;
                transform: translateY(-1px);
                box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
            }
            
            .filter-btn.active {
                background-color: #007bff;
                border-color: #007bff;
                color: white;
                box-shadow: 0 2px 4px rgba(0, 123, 255, 0.3);
            }
            
            .filter-btn[data-filter="passed"]:hover,
            .filter-btn[data-filter="passed"].active {
                background-color: #28a745;
                border-color: #28a745;
                color: white;
            }
            
            .filter-btn[data-filter="failed"]:hover,
            .filter-btn[data-filter="failed"].active {
                background-color: #dc3545;
                border-color: #dc3545;
                color: white;
            }
            
            .filter-btn[data-filter="skipped"]:hover,
            .filter-btn[data-filter="skipped"].active {
                background-color: #ffc107;
                border-color: #ffc107;
                color: #212529;
            }
            
            .filter-btn[data-filter="retried"]:hover,
            .filter-btn[data-filter="retried"].active {
                background-color: #17a2b8;
                border-color: #17a2b8;
                color: white;
            }
            
            .scenario.hidden {
                display: none;
            }
            
            .feature {
                background: white;
                padding: 25px;
                border-radius: 10px;
                box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
            }
            
            .feature h2 {
                margin-top: 0;
                color: #333;
                border-bottom: 2px solid #eee;
                padding-bottom: 10px;
            }
            
            .scenario {
                margin: 20px 0;
                border-radius: 8px;
                overflow: hidden;
                border-left: 5px solid #ddd;
                background: #fafafa;
            }
            
            .scenario.passed { border-left-color: #28a745; }
            .scenario.failed { border-left-color: #dc3545; }
            .scenario.skipped { border-left-color: #ffc107; }
            
            .scenario-header {
                padding: 15px 20px;
                background: white;
                display: flex;
                justify-content: between;
                align-items: center;
                flex-wrap: wrap;
            }
            
            .scenario-header h3 {
                margin: 0;
                flex-grow: 1;
                color: #333;
            }
            
            .scenario-meta {
                display: flex;
                gap: 15px;
                align-items: center;
                flex-wrap: wrap;
            }
            
            .status {
                padding: 4px 12px;
                border-radius: 20px;
                font-size: 0.85em;
                font-weight: bold;
                text-transform: uppercase;
            }
            
            .status.passed {
                background-color: #d4edda;
                color: #155724;
            }
            
            .status.failed {
                background-color: #f8d7da;
                color: #721c24;
            }
            
            .status.skipped {
                background-color: #fff3cd;
                color: #856404;
            }
            
            .duration {
                color: #666;
                font-size: 0.9em;
            }
            
            .retry-count {
                background-color: #d1ecf1;
                color: #0c5460;
                padding: 2px 8px;
                border-radius: 12px;
                font-size: 0.8em;
                font-weight: bold;
            }
            
            .tags {
                padding: 0 20px 15px;
                background: white;
            }
            
            .tag {
                display: inline-block;
                background-color: #e9ecef;
                color: #495057;
                padding: 2px 8px;
                border-radius: 12px;
                font-size: 0.8em;
                margin-right: 8px;
                margin-bottom: 4px;
            }
            
            .error-details {
                padding: 15px 20px;
                background: #fff5f5;
                border-top: 1px solid #fed7d7;
            }
            
            .error-details h4 {
                margin-top: 0;
                color: #c53030;
            }
            
            .error-message {
                background: #fed7d7;
                padding: 10px;
                border-radius: 4px;
                color: #742a2a;
                margin-bottom: 10px;
            }
            
            .error-summary {
                background: #fff3cd;
                border: 1px solid #ffeaa7;
                padding: 12px;
                border-radius: 6px;
                margin-bottom: 10px;
                color: #856404;
                font-size: 1em;
            }
            
            .error-summary strong {
                color: #b45309;
            }
            
            .technical-details {
                margin-top: 8px;
            }
            
            .technical-details summary {
                cursor: pointer;
                color: #6c757d;
                font-size: 0.9em;
                padding: 8px;
                background: #f8f9fa;
                border: 1px solid #e9ecef;
                border-radius: 4px;
                outline: none;
                transition: background-color 0.2s ease;
            }
            
            .technical-details summary:hover {
                background: #e2e6ea;
                color: #495057;
            }
            
            .technical-details[open] summary {
                border-bottom-left-radius: 0;
                border-bottom-right-radius: 0;
                border-bottom: none;
                margin-bottom: 0;
            }
            
            .technical-error {
                background: #f8f9fa;
                border: 1px solid #e9ecef;
                border-top: none;
                border-bottom-left-radius: 4px;
                border-bottom-right-radius: 4px;
                padding: 12px;
                font-family: 'Courier New', monospace;
                font-size: 0.85em;
                color: #495057;
                white-space: pre-wrap;
                word-break: break-word;
                max-height: 200px;
                overflow-y: auto;
            }
            
            .stack-trace {
                background: #f7fafc;
                padding: 10px;
                border-radius: 4px;
                font-size: 0.85em;
                color: #4a5568;
                overflow-x: auto;
                white-space: pre-wrap;
                max-height: 300px;
                overflow-y: auto;
            }
            
            details {
                margin-top: 10px;
            }
            
            summary {
                cursor: pointer;
                color: #4299e1;
                font-weight: bold;
            }
            
            summary:hover {
                color: #3182ce;
            }
            
            .steps-section {
                padding: 15px 20px;
                background: #f8f9fa;
                border-top: 1px solid #e9ecef;
            }
            
            .steps-section h4 {
                margin-top: 0;
                margin-bottom: 15px;
                color: #495057;
                font-size: 1.1em;
            }
            
            .steps {
                display: flex;
                flex-direction: column;
                gap: 8px;
            }
            
            .step {
                background: white;
                border-radius: 6px;
                border-left: 4px solid #ddd;
                padding: 12px 15px;
                transition: all 0.2s ease;
            }
            
            .step.passed { border-left-color: #28a745; }
            .step.failed { border-left-color: #dc3545; }
            .step.skipped { border-left-color: #ffc107; }
            .step.pending { border-left-color: #17a2b8; }
            
            .step-header {
                display: flex;
                align-items: center;
                justify-content: space-between;
                flex-wrap: wrap;
                gap: 10px;
            }
            
            .step-keyword {
                font-weight: bold;
                color: #6c757d;
                min-width: 60px;
                font-size: 0.9em;
            }
            
            .step-text {
                flex-grow: 1;
                color: #333;
                font-weight: 500;
            }
            
            .step-meta {
                display: flex;
                align-items: center;
                gap: 10px;
            }
            
            .step-status {
                padding: 2px 8px;
                border-radius: 12px;
                font-size: 0.75em;
                font-weight: bold;
                text-transform: uppercase;
            }
            
            .step-status.passed {
                background-color: #d4edda;
                color: #155724;
            }
            
            .step-status.failed {
                background-color: #f8d7da;
                color: #721c24;
            }
            
            .step-status.skipped {
                background-color: #fff3cd;
                color: #856404;
            }
            
            .step-status.pending {
                background-color: #d1ecf1;
                color: #0c5460;
            }
            
            .step-duration {
                color: #6c757d;
                font-size: 0.85em;
                font-weight: normal;
            }
            
            .step-error {
                margin-top: 10px;
                padding: 10px;
                background-color: #fff5f5;
                border: 1px solid #fed7d7;
                border-radius: 4px;
            }
            
            .step-error-message {
                color: #c53030;
                font-size: 0.9em;
                font-family: 'Courier New', monospace;
            }
            
            .step-screenshot {
                margin-top: 10px;
            }
            
            .step-screenshot details {
                background-color: #f8f9fa;
                border: 1px solid #e9ecef;
                border-radius: 4px;
                padding: 8px;
            }
            
            .step-screenshot summary {
                cursor: pointer;
                color: #007bff;
                font-weight: bold;
                padding: 4px 8px;
                border-radius: 4px;
                transition: background-color 0.2s ease;
            }
            
            .step-screenshot summary:hover {
                background-color: #e7f1ff;
            }
            
            .screenshot-img {
                max-width: 100%;
                height: auto;
                border: 1px solid #ddd;
                border-radius: 4px;
                margin-top: 10px;
                box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
                cursor: pointer;
                transition: transform 0.2s ease;
            }
            
            .screenshot-img:hover {
                transform: scale(1.02);
            }
            
            /* Modal styles for full-size screenshot viewing */
            .screenshot-modal {
                display: none;
                position: fixed;
                z-index: 1000;
                left: 0;
                top: 0;
                width: 100%;
                height: 100%;
                background-color: rgba(0, 0, 0, 0.9);
            }
            
            .screenshot-modal img {
                display: block;
                margin: auto;
                max-width: 90%;
                max-height: 90%;
                margin-top: 5%;
            }
            
            .close-modal {
                position: absolute;
                top: 15px;
                right: 35px;
                color: #f1f1f1;
                font-size: 40px;
                font-weight: bold;
                cursor: pointer;
            }
            """;
    }
    
    private String getScenarioKey(TestCase testCase) {
        return testCase.getUri().toString() + ":" + testCase.getLocation().getLine();
    }
    
    private String formatDuration(long milliseconds) {
        if (milliseconds < 1000) {
            return milliseconds + "ms";
        } else if (milliseconds < 60000) {
            return String.format("%.1fs", milliseconds / 1000.0);
        } else {
            long minutes = milliseconds / 60000;
            long seconds = (milliseconds % 60000) / 1000;
            return String.format("%dm %ds", minutes, seconds);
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
    
    private String formatErrorMessage(String rawError) {
        if (rawError == null || rawError.trim().isEmpty()) {
            return "";
        }
        
        StringBuilder formatted = new StringBuilder();
        
        // Extract user-friendly error summary
        String summary = extractErrorSummary(rawError);
        if (!summary.isEmpty()) {
            formatted.append("<div class=\"error-summary\">")
                    .append("<strong>Issue: </strong>")
                    .append(escapeHtml(summary))
                    .append("</div>");
        }
        
        // Add collapsible technical details
        formatted.append("<details class=\"technical-details\">")
                .append("<summary>Technical Details</summary>")
                .append("<div class=\"technical-error\">")
                .append(escapeHtml(rawError))
                .append("</div>")
                .append("</details>");
        
        return formatted.toString();
    }
    
    private String extractErrorSummary(String rawError) {
        if (rawError == null) return "";
        
        // Handle Selenium timeout errors
        if (rawError.contains("Expected condition failed: waiting for visibility")) {
            String element = extractXPath(rawError);
            return "Element not visible within timeout period" + 
                   (element.isEmpty() ? "" : ": " + element);
        }
        
        if (rawError.contains("Expected condition failed: waiting for element to be clickable")) {
            String element = extractXPath(rawError);
            return "Element not clickable within timeout period" + 
                   (element.isEmpty() ? "" : ": " + element);
        }
        
        if (rawError.contains("no such element")) {
            String element = extractXPath(rawError);
            return "Element not found on the page" + 
                   (element.isEmpty() ? "" : ": " + element);
        }
        
        if (rawError.contains("element not interactable")) {
            return "Element cannot be interacted with (may be hidden or disabled)";
        }
        
        if (rawError.contains("TimeoutException")) {
            return "Operation timed out waiting for expected condition";
        }
        
        if (rawError.contains("AssertionError")) {
            return "Test assertion failed - expected condition was not met";
        }
        
        if (rawError.contains("NoSuchElementException")) {
            return "Required element could not be located on the page";
        }
        
        if (rawError.contains("StaleElementReferenceException")) {
            return "Element is no longer attached to the page (page may have refreshed)";
        }
        
        // Generic fallback - take first line as summary
        String[] lines = rawError.split("\\r?\\n");
        if (lines.length > 0) {
            String firstLine = lines[0].trim();
            if (firstLine.length() > 100) {
                return firstLine.substring(0, 97) + "...";
            }
            return firstLine;
        }
        
        return "Test execution failed";
    }
    
    private String extractXPath(String errorMessage) {
        // Extract XPath from error messages like "By.xpath: /html/body/..."
        int xpathStart = errorMessage.indexOf("By.xpath: ");
        if (xpathStart != -1) {
            int start = xpathStart + 10; // length of "By.xpath: "
            int end = errorMessage.indexOf(" ", start);
            if (end == -1) {
                end = errorMessage.indexOf("\\n", start);
            }
            if (end == -1) {
                end = Math.min(start + 50, errorMessage.length()); // limit to 50 chars
            }
            return errorMessage.substring(start, end);
        }
        return "";
    }
    
    private void handleTestStepStarted(TestStepStarted event) {
        String currentKey = currentScenarioKey.get(Thread.currentThread().getName());
        if (currentKey != null) {
            TestStep testStep = event.getTestStep();
            String stepText = "";
            String keyword = "Step";
            
            // Check if it's a regular Gherkin step (not hook)
            if (testStep.getClass().getSimpleName().equals("PickleStepTestStep")) {
                // Get the current step counter for this scenario
                Integer stepIndex = scenarioStepCounters.get(currentKey);
                if (stepIndex != null) {
                    // Try to find the corresponding Gherkin step text from the feature file
                    String featureUri = null;
                    
                    // Get the TestCase to extract URI
                    try {
                        // The currentKey contains scenario location info, extract the URI part
                        if (currentKey.contains("file:")) {
                            // Extract everything before "_attempt_"
                            String scenarioKey = currentKey.substring(0, currentKey.indexOf("_attempt_"));
                            // Find the URI part (everything before the line number)
                            int colonIndex = scenarioKey.lastIndexOf(":");
                            if (colonIndex > 0) {
                                featureUri = scenarioKey.substring(0, colonIndex);
                            }
                        }
                        
                        logger.debug("HTML: Looking for feature URI: {}", featureUri);
                        logger.debug("HTML: Available feature URIs: {}", featureStepTexts.keySet());
                    } catch (Exception e) {
                        logger.debug("HTML: Error extracting feature URI: {}", e.getMessage());
                    }
                    
                    if (featureUri != null && featureStepTexts.containsKey(featureUri)) {
                        List<String> stepTexts = featureStepTexts.get(featureUri);
                        if (stepIndex < stepTexts.size()) {
                            String gherkinStep = stepTexts.get(stepIndex);
                            // Extract keyword and text
                            String[] parts = gherkinStep.split("\\s+", 2);
                            if (parts.length >= 2) {
                                keyword = parts[0];
                                stepText = parts[1];
                            } else {
                                stepText = gherkinStep;
                            }
                            
                            // Increment step counter
                            scenarioStepCounters.put(currentKey, stepIndex + 1);
                            logger.debug("HTML: Using Gherkin step: {} {}", keyword, stepText);
                        } else {
                            // Fallback if we run out of extracted steps
                            stepText = testStep.getCodeLocation() != null ? "Step at " + testStep.getCodeLocation() : "Unknown step";
                            logger.debug("HTML: Step index {} exceeds available Gherkin steps ({}), using fallback", stepIndex, stepTexts.size());
                        }
                    } else {
                        // No Gherkin steps extracted, use reflection fallback
                        stepText = extractStepUsingReflection(testStep);
                        if (stepText.isEmpty()) {
                            stepText = testStep.getCodeLocation() != null ? "Step at " + testStep.getCodeLocation() : "Unknown step";
                        }
                    }
                }
            } else {
                // For hook steps or other non-Gherkin steps
                stepText = testStep.getCodeLocation() != null ? "Hook at " + testStep.getCodeLocation() : "Unknown step";
                keyword = "Hook";
            }
            
            StepInfo stepInfo = new StepInfo(keyword, stepText);
            List<StepInfo> steps = scenarioSteps.get(currentKey);
            if (steps != null) {
                steps.add(stepInfo);
                logger.debug("HTML: Step started: {} {}", keyword, stepText);
            }
        }
    }
    
    private String extractStepUsingReflection(TestStep testStep) {
        try {
            if (testStep.getClass().getSimpleName().equals("PickleStepTestStep")) {
                java.lang.reflect.Method getStepMethod = testStep.getClass().getMethod("getStep");
                Object pickleStep = getStepMethod.invoke(testStep);
                
                if (pickleStep != null) {
                    java.lang.reflect.Method getTextMethod = pickleStep.getClass().getMethod("getText");
                    Object textObj = getTextMethod.invoke(pickleStep);
                    if (textObj != null) {
                        return textObj.toString().trim();
                    }
                }
            }
        } catch (Exception e) {
            logger.debug("Reflection extraction failed: {}", e.getMessage());
        }
        return "";
    }
    
    private void handleTestStepFinished(TestStepFinished event) {
        String currentKey = currentScenarioKey.get(Thread.currentThread().getName());
        if (currentKey != null) {
            List<StepInfo> steps = scenarioSteps.get(currentKey);
            if (steps != null && !steps.isEmpty()) {
                StepInfo lastStep = steps.get(steps.size() - 1);
                lastStep.duration = System.currentTimeMillis() - lastStep.startTime;
                lastStep.status = event.getResult().getStatus();
                
                if (event.getResult().getError() != null) {
                    lastStep.errorMessage = event.getResult().getError().getMessage();
                }
                
                // Capture screenshot for failed steps or optionally for all steps
                if (lastStep.status == Status.FAILED || lastStep.status == Status.PASSED) {
                    lastStep.screenshotPath = captureScreenshot(lastStep.name, lastStep.status);
                }
                
                logger.debug("HTML: Step finished: {} {} -> {} ({}ms)", 
                    lastStep.keyword, lastStep.name, lastStep.status, lastStep.duration);
            }
        }
    }
    
    private String captureScreenshot(String stepName, Status status) {
        try {
            if (TestBase.driver != null) {
                String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
                String sanitizedStepName = stepName.replaceAll("[^a-zA-Z0-9]", "_").substring(0, Math.min(stepName.length(), 50));
                String screenshotName = sanitizedStepName + "_" + status.toString().toLowerCase() + "_" + timestamp + ".png";
                
                File screenshotFile = ((TakesScreenshot) TestBase.driver).getScreenshotAs(OutputType.FILE);
                File targetDir = new File("target/cucumberReports/screenshots");
                if (!targetDir.exists()) {
                    targetDir.mkdirs();
                }
                
                File targetFile = new File(targetDir, screenshotName);
                FileUtils.copyFile(screenshotFile, targetFile);
                
                String relativePath = "screenshots/" + screenshotName;
                logger.debug("Screenshot captured: {}", relativePath);
                return relativePath;
            }
        } catch (Exception e) {
            logger.warn("Failed to capture screenshot for step: {}", stepName, e);
        }
        return null;
    }
    
    private String getStackTrace(Throwable throwable) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        throwable.printStackTrace(pw);
        return sw.toString();
    }
    
    private static class ScenarioTracker {
        String name;
        int attemptCount = 0;
        long startTime;
        long duration;
        Result latestResult;
        Status latestStatus;
        List<String> tags = new ArrayList<>();
    }
    
    private static class FinalScenarioResult {
        String name;
        Status status;
        long duration;
        int executionCount;
        List<String> tags = new ArrayList<>();
        String errorMessage;
        String stackTrace;
        List<StepInfo> steps = new ArrayList<>();
    }
    
    private static class StepInfo {
        String keyword;
        String name;
        Status status;
        long duration;
        String errorMessage;
        String screenshotPath;
        long startTime;
        
        StepInfo(String keyword, String name) {
            this.keyword = keyword;
            this.name = name;
            this.startTime = System.currentTimeMillis();
        }
    }
    
    private void saveExecutionData(long totalTime, long passedCount, long failedCount, long retriedCount) {
        try {
            // Set execution summary
            long skippedCount = finalResults.stream().mapToLong(r -> r.status == Status.SKIPPED ? 1 : 0).sum();
            TestExecutionData.ExecutionSummary summary = new TestExecutionData.ExecutionSummary(
                finalResults.size(), (int) passedCount, (int) failedCount, (int) skippedCount, (int) retriedCount, totalTime);
            currentExecutionData.setSummary(summary);
            
            // Set environment info (you can enhance this with actual environment data)
            currentExecutionData.setEnvironment(System.getProperty("test.environment", "unknown"));
            currentExecutionData.setBrowser(System.getProperty("browser", "chrome"));
            currentExecutionData.setBuildNumber(System.getProperty("build.number", "local"));
            currentExecutionData.setBranch(System.getProperty("git.branch", "main"));
            
            // Convert final results to scenario results
            List<TestExecutionData.ScenarioResult> scenarioResults = new ArrayList<>();
            for (FinalScenarioResult result : finalResults) {
                TestExecutionData.ScenarioResult scenarioResult = new TestExecutionData.ScenarioResult(
                    result.name, result.status.name(), result.duration, result.executionCount);
                
                // Categorize errors for better analysis
                if (result.errorMessage != null) {
                    scenarioResult.setErrorCategory(categorizeError(result.errorMessage));
                }
                
                scenarioResults.add(scenarioResult);
            }
            currentExecutionData.setScenarios(scenarioResults);
            
            // Save to historical data
            historicalDataManager.saveExecutionData(currentExecutionData);
            
            logger.info("Saved execution data for historical analysis: {}", currentExecutionData.getExecutionId());
        } catch (Exception e) {
            logger.error("Failed to save execution data for historical analysis", e);
        }
    }
    
    private String categorizeError(String errorMessage) {
        if (errorMessage == null) return "Unknown";
        
        String lowerError = errorMessage.toLowerCase();
        if (lowerError.contains("timeout") || lowerError.contains("waiting for")) {
            return "Timeout";
        } else if (lowerError.contains("no such element") || lowerError.contains("unable to locate")) {
            return "Element Not Found";
        } else if (lowerError.contains("not interactable") || lowerError.contains("not clickable")) {
            return "Element Not Interactable";
        } else if (lowerError.contains("stale element")) {
            return "Stale Element";
        } else if (lowerError.contains("assertion") || lowerError.contains("expected")) {
            return "Assertion Failure";
        } else if (lowerError.contains("network") || lowerError.contains("connection")) {
            return "Network Issue";
        } else {
            return "Other";
        }
    }
}