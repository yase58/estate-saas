# Backend image: Spring Boot app + local speech-to-text tools (whisper.cpp CLI and ffmpeg, ADR-0002).
# Targets: `dev` (JDK + tools, used by compose.dev.yaml) and the default runtime image (used in production).

# ---- whisper.cpp ----
# GGML_NATIVE=ON optimises for the CPU of the machine that builds the image; Coolify builds on the server
# that runs it, so that is what we want. Pass --build-arg WHISPER_NATIVE=OFF for a portable binary.
FROM eclipse-temurin:25-jdk AS whisper
ARG WHISPER_VERSION=v1.9.6
ARG WHISPER_NATIVE=ON
RUN apt-get update && apt-get install -y --no-install-recommends build-essential cmake git ca-certificates \
    && rm -rf /var/lib/apt/lists/*
RUN git clone --depth 1 --branch ${WHISPER_VERSION} https://github.com/ggml-org/whisper.cpp /src \
    && cmake -S /src -B /build -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF \
       -DWHISPER_BUILD_TESTS=OFF -DWHISPER_BUILD_SERVER=OFF -DGGML_NATIVE=${WHISPER_NATIVE} \
    && cmake --build /build --target whisper-cli -j"$(nproc)" \
    && install -m 0755 /build/bin/whisper-cli /usr/local/bin/whisper-cli

# ---- dev: JDK + STT tools; the source is bind-mounted by compose.dev.yaml ----
FROM eclipse-temurin:25-jdk AS dev
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg libgomp1 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=whisper /usr/local/bin/whisper-cli /usr/local/bin/whisper-cli

# ---- build ----
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests

# ---- runtime ----
FROM eclipse-temurin:25-jre
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg libgomp1 \
    && rm -rf /var/lib/apt/lists/*
COPY --from=whisper /usr/local/bin/whisper-cli /usr/local/bin/whisper-cli
WORKDIR /app
RUN useradd --system --uid 10001 app && mkdir -p /data/storage /data/models && chown -R app /data
COPY --from=build /workspace/target/*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "/app/app.jar"]
