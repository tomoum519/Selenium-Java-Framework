@echo off
echo Opening Cucumber Test Reports...
echo.

REM Check if reports exist
if exist "target\cucumber-html-report" (
    echo Opening Cucumber HTML Report...
    start "" "target\cucumber-html-report"
) else if exist "target\cucumberReports\cucumber-pretty.html" (
    echo Opening Cucumber Pretty Report...
    start "" "target\cucumberReports\cucumber-pretty.html"
) else (
    echo No reports found! Please run tests first: mvn test
    echo.
    echo Reports will be generated in:
    echo - target\cucumber-html-report
    echo - target\surefire-reports\index.html
)

REM Also open TestNG reports if available
if exist "target\surefire-reports\index.html" (
    echo Opening TestNG Report...
    start "" "target\surefire-reports\index.html"
)

echo.
echo Report locations:
echo - Cucumber: target\cucumber-html-report
echo - TestNG: target\surefire-reports\index.html
pause