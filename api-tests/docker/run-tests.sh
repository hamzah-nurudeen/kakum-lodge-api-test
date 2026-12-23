# Runs the tests, then makes the report even if a test failed, and ends with the tests' own result.
mvn -B test
result=$?

mvn -B allure:report
cp target/allure-report/index.html /reports/allure-report.html

exit $result
