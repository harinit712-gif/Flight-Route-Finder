FROM eclipse-temurin:21-jdk
WORKDIR /app
COPY src/main/java ./src/main/java
COPY src/main/resources ./src/main/resources
RUN mkdir -p out && javac --add-modules jdk.httpserver -d out src/main/java/com/harini/flightroute/FlightRouteFinder.java && cp -R src/main/resources/* out/
ENV PORT=8080
EXPOSE 8080
CMD ["java", "--add-modules", "jdk.httpserver", "-cp", "out", "com.harini.flightroute.FlightRouteFinder"]
