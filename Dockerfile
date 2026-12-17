FROM eclipse-temurin:26-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B package -DskipTests

FROM eclipse-temurin:26-jdk
WORKDIR /app
COPY --from=build /app/target/demo-0.0.1-SNAPSHOT.jar /app/server.jar
COPY uploads/ uploads/
USER 10001
CMD ["java","-XX:MaxRAMPercentage=50","-XX:+UseSerialGC","-jar","/app/server.jar"]
