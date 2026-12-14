# syntax=docker/dockerfile:1
# Kubata Stay API. Build from backend/: docker build -t kubatastay-backend .

FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
	&& cp target/backend-*.jar /src/app.jar

FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 --home /app kubata \
	&& mkdir -p /app /data/photos /data/documents \
	&& chown -R kubata /app /data
WORKDIR /app
COPY --from=build /src/app.jar app.jar
USER kubata
ENV PHOTO_DIR=/data/photos \
	DOCUMENT_DIR=/data/documents \
	JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
