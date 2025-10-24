package Utilities;

import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Self-healing element locator that can adapt when original locators fail
 */
public class SelfHealingLocator {
    private static final Logger logger = LoggerFactory.getLogger(SelfHealingLocator.class);
    
    private static final Map<String, LocatorCache> locatorCache = new ConcurrentHashMap<>();
    private static final Map<String, Integer> healingSuccessCount = new ConcurrentHashMap<>();
    private static final SelfHealingAnalyzer analyzer = new SelfHealingAnalyzer();
    
    private final WebDriver driver;
    private final String testContext; // Test method or page context
    
    public SelfHealingLocator(WebDriver driver, String testContext) {
        this.driver = driver;
        this.testContext = testContext;
    }
    
    /**
     * Find element with self-healing capabilities
     */
    public WebElement findElement(By originalLocator) {
        return findElement(originalLocator, null);
    }
    
    /**
     * Find element with self-healing and fallback description
     */
    public WebElement findElement(By originalLocator, String elementDescription) {
        String locatorKey = generateLocatorKey(originalLocator, elementDescription);
        
        try {
            // Try original locator first
            WebElement element = driver.findElement(originalLocator);
            
            // Update success cache
            updateSuccessfulLocator(locatorKey, originalLocator);
            
            return element;
            
        } catch (NoSuchElementException e) {
            logger.info("Original locator failed, attempting self-healing: {}", originalLocator);
            
            // Try cached alternative locators first
            WebElement element = tryAlternativeLocators(locatorKey, originalLocator);
            if (element != null) {
                return element;
            }
            
            // Generate new locators based on page analysis
            element = attemptSelfHealing(originalLocator, elementDescription, locatorKey);
            if (element != null) {
                return element;
            }
            
            // If all healing attempts fail, throw original exception
            logger.error("Self-healing failed for locator: {}", originalLocator);
            throw new NoSuchElementException("Element not found even after self-healing attempts: " + originalLocator);
        }
    }
    
    /**
     * Find multiple elements with self-healing
     */
    public List<WebElement> findElements(By originalLocator) {
        try {
            return driver.findElements(originalLocator);
        } catch (Exception e) {
            logger.info("Original locator failed for multiple elements, attempting healing: {}", originalLocator);
            
            // Try alternative approaches for multiple elements
            List<By> alternatives = generateAlternativeLocators(originalLocator, null);
            for (By alternative : alternatives) {
                try {
                    List<WebElement> elements = driver.findElements(alternative);
                    if (!elements.isEmpty()) {
                        logger.info("Self-healing successful with alternative locator: {}", alternative);
                        return elements;
                    }
                } catch (Exception ignored) {
                    // Continue trying other alternatives
                }
            }
            
            return new ArrayList<>(); // Return empty list if no elements found
        }
    }
    
    private String generateLocatorKey(By locator, String description) {
        String desc = description != null ? description : "";
        return testContext + ":" + locator.toString() + ":" + desc;
    }
    
    private void updateSuccessfulLocator(String locatorKey, By locator) {
        LocatorCache cache = locatorCache.computeIfAbsent(locatorKey, k -> new LocatorCache());
        cache.lastSuccessfulLocator = locator;
        cache.successCount++;
        cache.lastSuccess = System.currentTimeMillis();
    }
    
    private WebElement tryAlternativeLocators(String locatorKey, By originalLocator) {
        LocatorCache cache = locatorCache.get(locatorKey);
        if (cache == null || cache.alternativeLocators.isEmpty()) {
            return null;
        }
        
        // Try previously successful alternatives first
        List<By> sortedAlternatives = cache.alternativeLocators.keySet().stream()
                .sorted((a, b) -> cache.getSuccessRate(b).compareTo(cache.getSuccessRate(a)))
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
        
        for (By alternative : sortedAlternatives) {
            try {
                WebElement element = driver.findElement(alternative);
                logger.info("Alternative locator successful: {}", alternative);
                cache.updateAlternativeSuccess(alternative);
                return element;
            } catch (NoSuchElementException ignored) {
                cache.updateAlternativeFailure(alternative);
            }
        }
        
        return null;
    }
    
    private WebElement attemptSelfHealing(By originalLocator, String elementDescription, String locatorKey) {
        logger.info("Starting self-healing analysis for: {}", originalLocator);
        
        // Generate multiple alternative locators
        List<By> alternatives = generateAlternativeLocators(originalLocator, elementDescription);
        
        LocatorCache cache = locatorCache.computeIfAbsent(locatorKey, k -> new LocatorCache());
        
        for (By alternative : alternatives) {
            try {
                WebElement element = driver.findElement(alternative);
                logger.info("Self-healing successful! New locator: {}", alternative);
                
                // Cache the successful alternative
                cache.addAlternativeLocator(alternative);
                cache.updateAlternativeSuccess(alternative);
                
                // Update global success metrics
                healingSuccessCount.merge(testContext, 1, Integer::sum);
                
                // Analyze why original failed and new succeeded
                analyzer.analyzeHealingSuccess(originalLocator, alternative, elementDescription);
                
                return element;
                
            } catch (NoSuchElementException ignored) {
                cache.updateAlternativeFailure(alternative);
                // Continue trying other alternatives
            }
        }
        
        logger.warn("All self-healing attempts failed for: {}", originalLocator);
        return null;
    }
    
    private List<By> generateAlternativeLocators(By originalLocator, String elementDescription) {
        List<By> alternatives = new ArrayList<>();
        String originalString = originalLocator.toString();
        
        // Analyze original locator type and generate alternatives
        if (originalString.contains("By.xpath:")) {
            alternatives.addAll(generateXPathAlternatives(originalLocator));
        } else if (originalString.contains("By.id:")) {
            alternatives.addAll(generateIdAlternatives(originalLocator));
        } else if (originalString.contains("By.className:")) {
            alternatives.addAll(generateClassAlternatives(originalLocator));
        } else if (originalString.contains("By.cssSelector:")) {
            alternatives.addAll(generateCssAlternatives(originalLocator));
        }
        
        // Add generic alternatives based on common patterns
        alternatives.addAll(generateGenericAlternatives(elementDescription));
        
        return alternatives;
    }
    
    private List<By> generateXPathAlternatives(By originalLocator) {
        List<By> alternatives = new ArrayList<>();
        String xpath = extractLocatorValue(originalLocator.toString());
        
        // Try more flexible xpath variants
        alternatives.add(By.xpath(xpath.replaceAll("\\[\\d+\\]", ""))); // Remove indices
        
        // Try relative paths
        if (xpath.startsWith("//")) {
            alternatives.add(By.xpath("." + xpath));
        }
        
        // Try contains() instead of exact text
        if (xpath.contains("text()=")) {
            String containsXpath = xpath.replaceAll("text\\(\\)='([^']+)'", "contains(text(),'$1')");
            alternatives.add(By.xpath(containsXpath));
        }
        
        // Try partial attribute matches
        if (xpath.contains("@")) {
            alternatives.add(By.xpath(xpath.replaceAll("@([^=]+)='([^']+)'", "contains(@$1,'$2')")));
        }
        
        // Try ancestor/descendant relationships
        if (xpath.contains("/")) {
            alternatives.add(By.xpath(xpath.replace("/", "//")));
        }
        
        return alternatives;
    }
    
    private List<By> generateIdAlternatives(By originalLocator) {
        List<By> alternatives = new ArrayList<>();
        String id = extractLocatorValue(originalLocator.toString());
        
        // Try partial ID match
        alternatives.add(By.xpath("//*[contains(@id,'" + id + "')]"));
        
        // Try name attribute with same value
        alternatives.add(By.name(id));
        
        // Try common ID variations
        alternatives.add(By.id(id.toLowerCase()));
        alternatives.add(By.id(id.toUpperCase()));
        
        // Try CSS selector
        alternatives.add(By.cssSelector("#" + id));
        alternatives.add(By.cssSelector("[id*='" + id + "']"));
        
        return alternatives;
    }
    
    private List<By> generateClassAlternatives(By originalLocator) {
        List<By> alternatives = new ArrayList<>();
        String className = extractLocatorValue(originalLocator.toString());
        
        // Try partial class match
        alternatives.add(By.xpath("//*[contains(@class,'" + className + "')]"));
        
        // Try CSS selector variations
        alternatives.add(By.cssSelector("." + className));
        alternatives.add(By.cssSelector("[class*='" + className + "']"));
        
        // Try splitting compound class names
        if (className.contains(" ")) {
            String[] classes = className.split(" ");
            for (String cls : classes) {
                alternatives.add(By.className(cls.trim()));
            }
        }
        
        return alternatives;
    }
    
    private List<By> generateCssAlternatives(By originalLocator) {
        List<By> alternatives = new ArrayList<>();
        String css = extractLocatorValue(originalLocator.toString());
        
        // Try xpath equivalent
        alternatives.add(convertCssToXpath(css));
        
        // Try more flexible CSS selectors
        if (css.contains(">")) {
            alternatives.add(By.cssSelector(css.replace(">", " ")));
        }
        
        if (css.contains(":nth-child")) {
            alternatives.add(By.cssSelector(css.replaceAll(":nth-child\\(\\d+\\)", "")));
        }
        
        return alternatives;
    }
    
    private List<By> generateGenericAlternatives(String elementDescription) {
        List<By> alternatives = new ArrayList<>();
        
        if (elementDescription != null && !elementDescription.isEmpty()) {
            String desc = elementDescription.toLowerCase();
            
            // Try finding by common attributes based on description
            if (desc.contains("button")) {
                alternatives.add(By.xpath("//button[contains(text(),'" + elementDescription + "')]"));
                alternatives.add(By.xpath("//input[@type='button' and contains(@value,'" + elementDescription + "')]"));
            }
            
            if (desc.contains("link")) {
                alternatives.add(By.xpath("//a[contains(text(),'" + elementDescription + "')]"));
                alternatives.add(By.linkText(elementDescription));
                alternatives.add(By.partialLinkText(elementDescription));
            }
            
            if (desc.contains("input") || desc.contains("field")) {
                alternatives.add(By.xpath("//input[contains(@placeholder,'" + elementDescription + "')]"));
                alternatives.add(By.xpath("//input[contains(@name,'" + elementDescription.replace(" ", "") + "')]"));
            }
        }
        
        return alternatives;
    }
    
    private String extractLocatorValue(String locatorString) {
        // Extract the actual locator value from the By.toString() format
        int colonIndex = locatorString.indexOf(": ");
        if (colonIndex > 0 && colonIndex < locatorString.length() - 2) {
            return locatorString.substring(colonIndex + 2);
        }
        return locatorString;
    }
    
    private By convertCssToXpath(String css) {
        // Simple CSS to XPath conversion for common cases
        if (css.startsWith("#")) {
            return By.xpath("//*[@id='" + css.substring(1) + "']");
        } else if (css.startsWith(".")) {
            return By.xpath("//*[contains(@class,'" + css.substring(1) + "')]");
        } else if (css.contains("[") && css.contains("]")) {
            // Handle attribute selectors
            return By.xpath("//" + css.replaceAll("\\[([^=]+)='([^']+)'\\]", "[@$1='$2']"));
        }
        
        return By.xpath("//" + css);
    }
    
    /**
     * Get healing statistics for monitoring
     */
    public static HealingStats getHealingStats() {
        HealingStats stats = new HealingStats();
        stats.totalCachedLocators = locatorCache.size();
        stats.totalHealingSuccesses = healingSuccessCount.values().stream().mapToInt(Integer::intValue).sum();
        stats.successfulHealingsByContext = new HashMap<>(healingSuccessCount);
        
        // Calculate success rates
        stats.cacheHitRate = locatorCache.values().stream()
                .mapToDouble(cache -> cache.alternativeLocators.isEmpty() ? 0.0 : 
                    cache.alternativeLocators.size() > 0 ? 1.0 : 0.0)
                .average()
                .orElse(0.0);
        
        return stats;
    }
    
    /**
     * Clear healing cache (useful for testing)
     */
    public static void clearCache() {
        locatorCache.clear();
        healingSuccessCount.clear();
        logger.info("Self-healing locator cache cleared");
    }
    
    // Inner classes
    private static class LocatorCache {
        By lastSuccessfulLocator;
        int successCount = 0;
        long lastSuccess = 0;
        Map<By, AlternativeStats> alternativeLocators = new ConcurrentHashMap<>();
        
        void addAlternativeLocator(By locator) {
            alternativeLocators.computeIfAbsent(locator, k -> new AlternativeStats());
        }
        
        void updateAlternativeSuccess(By locator) {
            AlternativeStats stats = alternativeLocators.computeIfAbsent(locator, k -> new AlternativeStats());
            stats.successCount++;
            stats.lastUsed = System.currentTimeMillis();
        }
        
        void updateAlternativeFailure(By locator) {
            AlternativeStats stats = alternativeLocators.get(locator);
            if (stats != null) {
                stats.failureCount++;
            }
        }
        
        Double getSuccessRate(By locator) {
            AlternativeStats stats = alternativeLocators.get(locator);
            if (stats == null || (stats.successCount + stats.failureCount) == 0) {
                return 0.0;
            }
            return (double) stats.successCount / (stats.successCount + stats.failureCount);
        }
    }
    
    private static class AlternativeStats {
        int successCount = 0;
        int failureCount = 0;
        long lastUsed = 0;
    }
    
    public static class HealingStats {
        public int totalCachedLocators;
        public int totalHealingSuccesses;
        public Map<String, Integer> successfulHealingsByContext;
        public double cacheHitRate;
    }
    
    // Separate analyzer class for detailed analysis
    private static class SelfHealingAnalyzer {
        private final Map<String, Pattern> commonFailurePatterns = new HashMap<>();
        
        SelfHealingAnalyzer() {
            // Initialize common failure patterns
            commonFailurePatterns.put("dynamic_id", Pattern.compile(".*id.*\\d+.*"));
            commonFailurePatterns.put("dynamic_class", Pattern.compile(".*class.*\\d+.*"));
            commonFailurePatterns.put("index_based", Pattern.compile(".*\\[\\d+\\].*"));
        }
        
        void analyzeHealingSuccess(By original, By successful, String description) {
            logger.info("HEALING ANALYSIS - Original: {} | Successful: {} | Context: {}", 
                original, successful, description);
            
            // This could be extended to machine learning approaches
            String originalStr = original.toString();
            String successfulStr = successful.toString();
            
            // Identify what made the healing successful
            if (originalStr.contains("[") && !successfulStr.contains("[")) {
                logger.info("HEALING INSIGHT: Removing array indices improved success");
            } else if (originalStr.contains("text()=") && successfulStr.contains("contains(text()")) {
                logger.info("HEALING INSIGHT: Using contains() instead of exact text match helped");
            } else if (originalStr.contains("By.id:") && successfulStr.contains("contains(@id")) {
                logger.info("HEALING INSIGHT: Partial ID matching was more resilient");
            }
        }
    }
}