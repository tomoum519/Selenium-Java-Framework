package Utilities;

import org.testng.IAnnotationTransformer;
import org.testng.annotations.ITestAnnotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * RetryListener automatically applies the SmartRetryAnalyzer to all test methods.
 * This ensures that all tests get intelligent retry functionality without manual annotation.
 */
public class RetryListener implements IAnnotationTransformer {
    
    @Override
    public void transform(ITestAnnotation annotation, Class testClass, Constructor testConstructor, Method testMethod) {
        // Use SmartRetryAnalyzer instead of basic RetryAnalyzer for intelligent retry decisions
        annotation.setRetryAnalyzer(SmartRetryAnalyzer.class);
    }
}