# 🚀 Selenium Automation Framework - Configuration-Driven Upgrade Guide

## 📋 **What Changed?**

Your framework has been upgraded from **hard-coded values** to a **fully configuration-driven system**. Here's everything that changed and how to use it.

---

## 🔄 **Major Changes Summary**

### **Before (Hard-coded)**
```java
// Always Chrome, always staging URL
WebDriverManager.chromedriver().setup();
driver = new ChromeDriver();
driver.get("http://20.65.145.100:71/");
```

### **After (Configuration-driven)**
```java
// Dynamic browser and URL from configuration
driver = WebDriverFactory.createDriver();  // Reads config files!
```

---

## 📁 **New Files Created**

### 1. **`src/test/resources/browser.properties`**
**Purpose**: Browser and environment configurations
**Key Settings**:
```properties
# Browser Selection
browser.default=chrome                    # Which browser to use
browser.headless=false                   # Show/hide browser window

# Environment URLs
environment=staging                      # Current environment
app.url.staging=http://20.65.145.100:71/
app.url.production=https://production-url.com/

# Retry Configuration
retry.chrome.max.attempts=2              # Chrome gets 2 retries
retry.firefox.max.attempts=4             # Firefox gets 4 retries
smart.retry.enabled=true                 # Enable intelligent retry
```

### 2. **`src/test/java/Utilities/WebDriverFactory.java`**
**Purpose**: Centralized browser creation
**Features**:
- Dynamic browser selection (Chrome, Firefox, Edge, Safari)
- Headless mode support
- CI/CD optimizations
- Browser-specific performance settings

### 3. **`config.properties` (Updated)**
**Purpose**: Framework-wide settings
**Content**: Reporting, test execution, and framework metadata

---

## 🔧 **Modified Files**

### 1. **`TestBase.java`**
**Changes**:
- ❌ Removed: Hard-coded Chrome driver
- ❌ Removed: Hard-coded application URL
- ✅ Added: Dynamic browser creation via WebDriverFactory
- ✅ Added: Configuration-driven screenshot management
- ✅ Added: Better logging with SLF4J

### 2. **`SmartRetryAnalyzer.java`**
**Changes**:
- ✅ Added: ConfigManager integration
- ✅ Added: Browser-specific retry limits from configuration
- ✅ Added: Enhanced logging with configuration details

---

## 🎯 **How to Use the New System**

### **🌐 Browser Selection**

#### **Method 1: Edit Configuration File**
Edit `src/test/resources/browser.properties`:
```properties
browser.default=firefox    # Change from chrome to firefox
```

#### **Method 2: Command Line Override**
```bash
# Run with Chrome
mvn test -Dbrowser=chrome

# Run with Firefox
mvn test -Dbrowser=firefox

# Run with Edge
mvn test -Dbrowser=edge

# Run in headless mode
mvn test -Dbrowser=chrome -Dbrowser.headless=true
```

### **🌍 Environment Selection**

#### **Change Environment URL**
Edit `src/test/resources/browser.properties`:
```properties
environment=production     # Switch to production
```

Or command line:
```bash
mvn test -Denvironment=production
```

#### **Add New Environment**
Add to `browser.properties`:
```properties
app.url.newenv=http://newenv.example.com/
```

Then use:
```bash
mvn test -Denvironment=newenv
```

### **🔄 Retry Configuration**

#### **Current Settings**:
```properties
retry.chrome.max.attempts=2      # Chrome: 2 retries
retry.firefox.max.attempts=4     # Firefox: 4 retries
retry.edge.max.attempts=3        # Edge: 3 retries
```

#### **To Change Retry Attempts**:

**Permanent (All Tests)**:
Edit `browser.properties`:
```properties
retry.chrome.max.attempts=5     # Increase to 5 retries
```

**Temporary (Single Run)**:
```bash
mvn test -Dretry.chrome.max.attempts=5
```

**Disable Retries**:
```bash
mvn test -Dsmart.retry.enabled=false
```

---

## 📊 **Real-World Usage Examples**

### **🏢 For Different Teams**

#### **QA Team - Comprehensive Testing**
```bash
mvn test -Dbrowser=chrome -Denvironment=staging -Dretry.chrome.max.attempts=3
```

#### **Dev Team - Quick Testing**
```bash
mvn test -Dbrowser=chrome -Dsmart.retry.enabled=false -Dbrowser.headless=true
```

#### **CI/CD Pipeline**
```bash
mvn test -Dci.environment=true -Dbrowser.headless=true -Dretry.chrome.max.attempts=2
```

### **🔧 For Different Scenarios**

#### **Flaky Environment - More Retries**
```bash
mvn test -Dretry.chrome.max.attempts=7 -Dretry.budget.test=10
```

#### **Stable Environment - Fewer Retries**
```bash
mvn test -Dretry.chrome.max.attempts=1
```

#### **Cross-Browser Testing**
```bash
# Test with Chrome
mvn test -Dbrowser=chrome -P chrome

# Test with Firefox
mvn test -Dbrowser=firefox -P firefox

# Test with Edge
mvn test -Dbrowser=edge -P edge
```

#### **Debug Mode**
```bash
mvn test -Dbrowser.debug.mode=true -Dbrowser.headless=false
```

---

## ⚙️ **Configuration Priority**

The system follows this priority order (highest to lowest):

1. **Command Line Parameters** (`-Dbrowser=firefox`)
2. **System Properties**
3. **browser.properties file**
4. **Default fallback values**

**Example**:
```bash
# browser.properties has: browser.default=chrome
# Command line has: -Dbrowser=firefox
# Result: Uses Firefox (command line wins)
```

---

## 🔍 **Configuration Reference**

### **Browser Configuration**
```properties
# Browser Selection
browser.default=chrome|firefox|edge|safari
browser.headless=true|false
browser.maximize.window=true|false
browser.debug.mode=true|false

# Timeouts (seconds)
browser.timeout.page.load=60
browser.timeout.implicit.wait=5
browser.timeout.script=30
```

### **Environment Configuration**
```properties
# Environment Selection
environment=staging|production|test|dev

# URLs
app.url.staging=http://staging-url.com/
app.url.production=https://production-url.com/
app.url.test=http://test-url.com/
app.url.dev=http://localhost:4200/
```

### **Retry Configuration**
```properties
# Browser-specific Retries
retry.chrome.max.attempts=2
retry.firefox.max.attempts=4
retry.edge.max.attempts=3

# Retry Features
smart.retry.enabled=true|false
self.healing.enabled=true|false

# Retry Budgets (prevents infinite retries)
retry.budget.suite=50        # Max retries for entire test suite
retry.budget.test=5          # Max retries per individual test
retry.budget.class=15        # Max retries per test class
```

### **Performance Configuration**
```properties
# Screenshots
screenshot.on.failure=true|false
screenshot.directory=screenshots

# Performance
chrome.disable.images=true|false
firefox.disable.images=true|false
parallel.enable=true|false
parallel.browser.count=3
```

---

## 🚨 **Troubleshooting**

### **Problem**: Test always uses Chrome despite configuration
**Solution**: Check command line parameters override configuration file
```bash
# Make sure you're not overriding with -Dbrowser=chrome
mvn test  # Without browser parameter
```

### **Problem**: Retries not working
**Solution**: Check if smart retry is enabled
```bash
mvn test -Dsmart.retry.enabled=true
```

### **Problem**: Wrong URL being used
**Solution**: Check environment setting
```bash
# Check current environment
mvn test -Denvironment=staging  # or production/test/dev
```

### **Problem**: Browser not starting
**Solution**: Check WebDriverManager setup
```bash
# Run with debug to see what's happening
mvn test -Dbrowser.debug.mode=true
```

---

## 📝 **Quick Command Reference**

| **Task** | **Command** |
|----------|-------------|
| Run with Chrome | `mvn test -Dbrowser=chrome` |
| Run with Firefox | `mvn test -Dbrowser=firefox` |
| Run headless | `mvn test -Dbrowser.headless=true` |
| Use production URL | `mvn test -Denvironment=production` |
| Increase retries | `mvn test -Dretry.chrome.max.attempts=5` |
| Disable retries | `mvn test -Dsmart.retry.enabled=false` |
| Debug mode | `mvn test -Dbrowser.debug.mode=true` |
| Specific tag | `mvn test -Dtags=@tag8` |

---

## 🎉 **Benefits of the New System**

✅ **No more hard-coded values** - Everything configurable
✅ **Multi-browser support** - Chrome, Firefox, Edge, Safari
✅ **Environment flexibility** - Easy switching between staging/production
✅ **Team-friendly** - Each developer can have different local settings
✅ **CI/CD ready** - Auto-detects CI environment and applies headless mode
✅ **Intelligent retries** - Browser-specific retry logic
✅ **Easy maintenance** - Change settings without touching code
✅ **Command-line power** - Override any setting on the fly

---

## 🔄 **Migration Notes**

### **What Broke?**
- Nothing! All existing tests should work without changes

### **What Improved?**
- Dynamic browser selection
- Environment-specific URLs
- Configurable retry attempts
- Better error handling
- Enhanced logging

### **Team Workflow**
1. **Developers**: Use command line overrides for quick testing
2. **QA Team**: Edit configuration files for permanent changes
3. **CI/CD**: Framework auto-detects CI environment

---

## 📞 **Need Help?**

**Configuration File Locations**:
- Browser settings: `src/test/resources/browser.properties`
- Framework settings: `config.properties`

**Most Common Commands**:
```bash
# Your current test with different browser
mvn test -Dbrowser=firefox

# Your current test with more retries
mvn test -Dretry.chrome.max.attempts=5

# Your current test in headless mode
mvn test -Dbrowser.headless=true
```

**Example for your @tag8 test**:
```bash
# Run your tag8 test with Firefox and 5 retries
mvn test -Dbrowser=firefox -Dretry.firefox.max.attempts=5
```

🎯 **Your framework is now fully configurable and ready for any environment!**