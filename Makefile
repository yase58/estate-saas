# Everything runs in Docker — no local JDK or Node required.
export UID := $(shell id -u)
export GID := $(shell id -g)

DEV := docker compose -f compose.dev.yaml
# Tests need the Docker socket (Testcontainers), so they run as root; ownership is fixed afterwards.
MVN_TEST := docker run --rm -v "$(CURDIR)":/workspace -w /workspace/backend \
	-v /var/run/docker.sock:/var/run/docker.sock \
	-e MAVEN_OPTS=-Dmaven.repo.local=/workspace/.cache/m2 \
	-e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal --add-host=host.docker.internal:host-gateway \
	eclipse-temurin:25-jdk
FIX_OWNER := docker run --rm -v "$(CURDIR)":/workspace alpine chown -R $(UID):$(GID) /workspace/backend/target /workspace/.cache

.PHONY: up down logs ps db-reset backend-test frontend-check check prod-up stt-model

up:            ## Start postgres, backend (:8080/api) and frontend (:5173) in the background
	$(DEV) up -d --build

down:          ## Stop the dev stack (keeps the database)
	$(DEV) down

logs:          ## Follow logs of all dev services
	$(DEV) logs -f

ps:            ## Show dev service status
	$(DEV) ps

db-reset:      ## Destroy the dev database volume (all local data!)
	$(DEV) down -v

backend-test:  ## Build backend and run all tests (Testcontainers)
	$(MVN_TEST) ./mvnw -B verify; status=$$?; $(FIX_OWNER); exit $$status

frontend-check: ## Regenerate API types, lint, type-check and build the frontend
	docker run --rm --user $(UID):$(GID) -e HOME=/workspace/.cache/home -v "$(CURDIR)":/workspace \
		-w /workspace/frontend node:24-alpine sh -c "npm install && npm run api:types && npm run lint && npm run build"

check: backend-test frontend-check ## Everything that must pass before a commit

prod-up:       ## Run the production compose stack locally (needs POSTGRES_PASSWORD, APP_DB_PASSWORD, APP_JWT_SECRET)
	docker compose up --build

stt-model:     ## Download the small development speech-to-text model into ./models (~60 MB)
	mkdir -p models
	test -f models/ggml-base-q5_1.bin || curl -fL -o models/ggml-base-q5_1.bin \
		https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin
