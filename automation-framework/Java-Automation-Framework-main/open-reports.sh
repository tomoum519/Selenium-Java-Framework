#!/bin/bash
echo "Opening Cucumber Test Reports..."
echo

# Check if reports exist
if [ -f "target/cucumber-reports/index.html" ]; then
    echo "Opening Cucumber HTML Report..."
    if command -v xdg-open > /dev/null; then
        xdg-open "target/cucumber-reports/index.html"
    elif command -v open > /dev/null; then
        open "target/cucumber-reports/index.html"
    else
        echo "Please open: target/cucumber-reports/index.html"
    fi
elif [ -f "target/cucumberReports/cucumber-pretty.html" ]; then
    echo "Opening Cucumber Pretty Report..."
    if command -v xdg-open > /dev/null; then
        xdg-open "target/cucumberReports/cucumber-pretty.html"
    elif command -v open > /dev/null; then
        open "target/cucumberReports/cucumber-pretty.html"
    fi
elif [ -f "target/cucumber-html-report" ]; then
    echo "Opening Cucumber HTML Report..."
    if command -v xdg-open > /dev/null; then
        xdg-open "target/cucumber-html-report"
    elif command -v open > /dev/null; then
        open "target/cucumber-html-report"
    fi
else
    echo "No reports found! Please run tests first: mvn test"
    echo
    echo "Reports will be generated in:"
    echo "- target/cucumber-reports/index.html"
    echo "- target/surefire-reports/index.html"
fi

# Also open TestNG reports if available
if [ -f "target/surefire-reports/index.html" ]; then
    echo "Opening TestNG Report..."
    if command -v xdg-open > /dev/null; then
        xdg-open "target/surefire-reports/index.html"
    elif command -v open > /dev/null; then
        open "target/surefire-reports/index.html"
    fi
fi

echo
echo "Report locations:"
echo "- Cucumber: target/cucumber-reports/index.html"  
echo "- TestNG: target/surefire-reports/index.html"