# Image de l'API (et du worker) : compilation puis exécution sur un JRE minimal.
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:25-jre
# Tesseract lit les CV scannés (français, anglais, arabe) ; les polices servent au rendu des PDF.
RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        tesseract-ocr tesseract-ocr-fra tesseract-ocr-eng tesseract-ocr-ara fontconfig fonts-liberation \
    && rm -rf /var/lib/apt/lists/*
RUN useradd --system --uid 10001 talenthub
WORKDIR /app
COPY --from=build /src/target/talenthub.jar app.jar
USER talenthub
EXPOSE 8080
# Le cache des polices de PDFBox doit être dans un dossier accessible en écriture.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Dpdfbox.fontcache=/tmp", "-jar", "app.jar"]
