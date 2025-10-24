package Utilities;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Post-processor that generates enhanced dashboard after test execution
 */
public class DashboardPostProcessor {
    private static final Logger logger = LoggerFactory.getLogger(DashboardPostProcessor.class);
    private static final String DASHBOARD_PATH = "target/cucumberReports/enhanced-dashboard.html";
    
    public static void generateDashboard() {
        try {
            EnhancedDashboardGenerator generator = new EnhancedDashboardGenerator();
            generator.generateDashboard(DASHBOARD_PATH);
            
            logger.info("Enhanced dashboard generated successfully: {}", DASHBOARD_PATH);
            logger.info("Open the dashboard at: file:///{}", 
                System.getProperty("user.dir").replace("\\", "/") + "/" + DASHBOARD_PATH);
        } catch (Exception e) {
            logger.error("Failed to generate enhanced dashboard", e);
        }
    }
    
    /**
     * Generate dashboard with custom output path
     */
    public static void generateDashboard(String outputPath) {
        try {
            EnhancedDashboardGenerator generator = new EnhancedDashboardGenerator();
            generator.generateDashboard(outputPath);
            
            logger.info("Enhanced dashboard generated successfully: {}", outputPath);
        } catch (Exception e) {
            logger.error("Failed to generate enhanced dashboard", e);
        }
    }
}