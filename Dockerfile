FROM node:22-bookworm-slim AS frontend
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci
COPY index.html tsconfig.json ./
COPY src/ src/
RUN VITE_ASK_URL=/api/ask npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build
COPY backend/pom.xml ./pom.xml
COPY backend/src/ src/
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=backend /build/target/assistant-backend.jar /app/assistant-backend.jar
COPY --from=frontend /build/dist/ /app/dist/
COPY backend/corpus/ /app/corpus/
COPY backend/certs/ /app/certs/
RUN mkdir /app/data && chown 10001:10001 /app/data
ENV HOST=0.0.0.0 PORT=8080 FRONTEND_DIST=/app/dist CORPUS_DIR=/app/corpus DB_PATH=/app/data/assistant.db
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/assistant-backend.jar"]
