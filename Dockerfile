FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B package -DskipTests
FROM eclipse-temurin:21-jre-jammy
RUN sed -i -E 's|https?://(archive|security)\.ubuntu\.com/ubuntu|https://azure.archive.ubuntu.com/ubuntu|g' /etc/apt/sources.list \
    && apt-get -o Acquire::https::Timeout=20 -o Acquire::Retries=2 -o APT::Update::Error-Mode=any update \
    && apt-get -o Acquire::https::Timeout=20 -o Acquire::Retries=2 install -y --no-install-recommends tesseract-ocr tesseract-ocr-script-beng \
    && rm -rf /var/lib/apt/lists/*
RUN groupadd -g 10001 assessment && useradd -M -u 10001 -g 10001 -s /usr/sbin/nologin assessment && mkdir -p /data/scripts && chown 10001:10001 /data/scripts
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
