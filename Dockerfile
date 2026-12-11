FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY SimpleJavaServer.java .
RUN javac -encoding UTF-8 -d /classes SimpleJavaServer.java

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /classes/ ./
COPY index.html mysql-connector-j-9.5.0.jar ./
USER 10001:10001
EXPOSE 8000
CMD ["java", "-cp", ".:mysql-connector-j-9.5.0.jar", "SimpleJavaServer"]
