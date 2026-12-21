FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends maven \
    && rm -rf /var/lib/apt/lists/*

COPY pom.xml .
COPY src ./src
# O Maven Central responde 429 (rate limit) em runners compartilhados do GitHub: tenta de novo com espera.
RUN for i in 1 2 3 4; do mvn -B -DskipTests package && break; [ "$i" = 4 ] && exit 1; sleep $((i * 30)); done \
    && mv target/*.jar /app/app.jar

FROM eclipse-temurin:25-jre
LABEL org.opencontainers.image.source=https://github.com/Arthur-MARKOWICZ/Controle_de_Rotina
# Vincula o pacote do GHCR a este repositório (permissões e visibilidade).
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

COPY --from=build /app/app.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
