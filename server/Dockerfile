# Built from the repository root, because the rules come from the app's own source files.
FROM gradle:8.14-jdk21 AS build
WORKDIR /src
COPY app/src/main/java/com/ege/newswidget app/src/main/java/com/ege/newswidget
COPY server server
RUN gradle -p server --no-daemon test installDist

FROM gcr.io/distroless/java21-debian12:nonroot
COPY --from=build /src/server/build/install/gozet-server/lib /app/lib
ENTRYPOINT ["java", "-XX:+UseSerialGC", "-XX:MaxRAMPercentage=70", "-XX:TieredStopAtLevel=1", "-Dstdout.encoding=UTF-8", "-Dfile.encoding=UTF-8", "-cp", "/app/lib/*", "com.ege.newswidget.MainKt"]
