# The test suite. Run it with docker-compose.yml, which also starts the API it tests.
FROM maven:3.10.2-eclipse-temurin-21
WORKDIR /tests

# Download the libraries and the report tool first, so changing a test does not download them again.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline allure:install

COPY src src
COPY docker/run-tests.sh .
CMD ["sh", "run-tests.sh"]
