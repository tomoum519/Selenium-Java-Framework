# 🚀 Automation Framework - Quick Reference Card

## 🎯 **Your Current Test Setup**
- **Tag**: `@tag8` (in TestRunner.java)
- **Current Browser**: Chrome (2 retries max)
- **Environment**: Staging
- **URL**: http://20.65.145.100:71/

---

## ⚡ **Most Used Commands**

### **Run Your Test with Different Browsers**
```bash
mvn test -Dbrowser=chrome     # Current default
mvn test -Dbrowser=firefox    # Switch to Firefox
mvn test -Dbrowser=edge       # Switch to Edge
```

### **Adjust Retry Attempts**
```bash
mvn test -Dretry.chrome.max.attempts=5     # More retries for flaky tests
mvn test -Dretry.chrome.max.attempts=1     # Faster runs, fewer retries
mvn test -Dsmart.retry.enabled=false       # No retries at all
```

### **Run in Different Modes**
```bash
mvn test -Dbrowser.headless=true          # No browser window (faster)
mvn test -Dbrowser.debug.mode=true        # Debug mode with extra logs
mvn test -Denvironment=production         # Use production URL
```

---

## 📁 **Configuration Files to Edit**

### **For Permanent Changes**
**File**: `src/test/resources/browser.properties`

**Common Changes**:
```properties
# Change default browser
browser.default=firefox

# Increase Chrome retries
retry.chrome.max.attempts=5

# Change environment
environment=production
```

---

## 🔧 **Current Configuration**

### **Retry Settings** *(from browser.properties)*
```properties
retry.chrome.max.attempts=2      # Chrome: 2 retries
retry.firefox.max.attempts=4     # Firefox: 4 retries
retry.edge.max.attempts=3        # Edge: 3 retries
```

### **URLs** *(from browser.properties)*
```properties
app.url.staging=http://20.65.145.100:71/        # Current
app.url.production=https://production-url.com/   # Available
app.url.test=http://test-environment.com/        # Available
```

---

## 🚨 **Quick Troubleshooting**

| **Problem** | **Solution** |
|-------------|--------------|
| Test always fails | `mvn test -Dretry.chrome.max.attempts=5` |
| Browser window distracting | `mvn test -Dbrowser.headless=true` |
| Test runs too slow | `mvn test -Dsmart.retry.enabled=false` |
| Need more debug info | `mvn test -Dbrowser.debug.mode=true` |
| Wrong URL being used | `mvn test -Denvironment=staging` |

---

## 📋 **Examples for Your @tag8 Test**

### **Normal Run**
```bash
mvn test  # Uses defaults: Chrome, 2 retries, staging URL
```

### **More Reliable Run**
```bash
mvn test -Dretry.chrome.max.attempts=5
```

### **Fast Debug Run**
```bash
mvn test -Dsmart.retry.enabled=false -Dbrowser.headless=true
```

### **Cross-Browser Test**
```bash
mvn test -Dbrowser=firefox -Dretry.firefox.max.attempts=3
```

### **Production Test**
```bash
mvn test -Denvironment=production -Dretry.chrome.max.attempts=3
```

---

## 💡 **Pro Tips**

1. **For Flaky Tests**: Increase retries
   ```bash
   mvn test -Dretry.chrome.max.attempts=7
   ```

2. **For Quick Debugging**: Disable retries
   ```bash
   mvn test -Dsmart.retry.enabled=false
   ```

3. **For CI/CD**: Framework auto-detects and runs headless

4. **For Team Settings**: Edit `browser.properties` file

5. **For Personal Settings**: Use command line parameters

---

## 🎯 **Command Template**
```bash
mvn test -Dbrowser=[chrome|firefox|edge] -Dretry.[browser].max.attempts=[1-10] -Denvironment=[staging|production|test]
```

**Your typical command**:
```bash
mvn test -Dbrowser=chrome -Dretry.chrome.max.attempts=3
```

---

*📝 Keep this reference handy for daily testing!*