# 서버 jar 는 먼저 로컬에서 만든다: ./gradlew :server:buildFatJar
# (모노레포라 컨테이너 안에서 gradle 을 돌리면 안드로이드 SDK 까지 필요해서)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY build/libs/server-all.jar app.jar
# Cloud Run 무료 인스턴스(512MiB)에 맞춤
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Dfile.encoding=UTF-8"
CMD ["java", "-jar", "app.jar"]
