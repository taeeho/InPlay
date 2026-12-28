# inplay — convenience commands. All builds run inside podman so host JDK
# version (Java 25 in dev) does not interfere with the pinned JDK 21.

.PHONY: help setup dev build check test test-integration test-headless trainer-test replay benchmark clean shell tasks compile mongo-up mongo-down mongo-logs

GRADLE_IMAGE := docker.io/gradle:8.10-jdk21
# ADR-009 headless 라이브 테스트 전용 — Chromium 포함. Playwright Java 버전(1.49.0)과 태그 일치 필요.
PLAYWRIGHT_IMAGE := mcr.microsoft.com/playwright/java:v1.49.0-noble
UV_IMAGE := ghcr.io/astral-sh/uv:python3.11-bookworm
UV_CACHE := inplay-uv-cache
TRAINER_RUN := podman run --rm \
	  -v $(UV_CACHE):/cache \
	  -e UV_CACHE_DIR=/cache/uv -e UV_PROJECT_ENVIRONMENT=/cache/venv -e UV_LINK_MODE=copy \
	  -e PYTHONDONTWRITEBYTECODE=1 -e RUFF_NO_CACHE=true -e OMP_NUM_THREADS=1 \
	  -w /app/python/trainer
GRADLE_CACHE := inplay-gradle-cache
GRADLE_RUN   := podman run --rm \
                  -v $(CURDIR):/app \
                  -v $(GRADLE_CACHE):/home/gradle/.gradle \
                  -w /app $(GRADLE_IMAGE)
PODMAN_SOCK   = $(patsubst unix://%,%,$(shell podman info --format '{{.Host.RemoteSocket.Path}}'))
TESTCONTAINERS_HOST_OVERRIDE ?= host.containers.internal
COMPOSE_FILE := infra/compose/podman-compose.yml
# compose 가 만드는 네트워크 (프로젝트명 = compose 파일의 폴더명)
COMPOSE_NET  := compose_default

PORT     ?= 8080
ENV_FILE ?= .env

help:
	@echo "Available targets:"
	@echo "  make setup        — enable the git hooks in .githooks (run once per clone)"
	@echo "  make dev          — run the app on http://127.0.0.1:$(PORT) (needs make mongo-up; reads $(ENV_FILE) if present)"
	@echo "  make check        — test + test-integration + trainer-test"
	@echo "  make build        — gradle build (compile + test all modules)"
	@echo "  make compile      — compile all modules only"
	@echo "  make test         — run all tests"
	@echo "  make test-integration — run ingest tests against a real MongoDB (Testcontainers)"
	@echo "  make test-headless — run KBO live headless test (Playwright Chromium image, real fetch)"
	@echo "  make trainer-test — lint + test the Python trainer"
	@echo "  make replay       — simulate, train, evaluate, export and run JVM parity + latency"
	@echo "  make benchmark    — run JVM parity + latency on the exported models"
	@echo "  make tasks        — list gradle tasks"
	@echo "  make clean        — gradle clean"
	@echo "  make shell        — interactive bash shell inside the gradle container"
	@echo "  make mongo-up     — start MongoDB + replica set (podman compose)"
	@echo "  make mongo-down   — stop MongoDB"
	@echo "  make mongo-logs   — tail MongoDB logs"

setup:
	git config core.hooksPath .githooks

# LocalDate 는 JVM 시간대 자정으로 저장되므로 TZ 를 고정한다.
# bootRun 은 실행 내내 공유 gradle 캐시를 잠가 다른 make 명령을 막으므로 jar 를 만들어 직접 실행한다.
# .env 의 MONGO_URI 는 localhost 기준이라 컨테이너 안에서 쓸 주소로 덮는다.
dev:
	podman run --rm --init --name inplay-dev \
	  -v $(CURDIR):/app \
	  -v $(GRADLE_CACHE):/home/gradle/.gradle \
	  --network $(COMPOSE_NET) \
	  -p 127.0.0.1:$(PORT):8080 \
	  $(if $(wildcard $(ENV_FILE)),--env-file $(ENV_FILE)) \
	  -e TZ=Asia/Seoul \
	  -e MONGO_URI=mongodb://mongo:27017/inplay \
	  -w /app $(GRADLE_IMAGE) \
	  sh -c "./gradlew --no-daemon :modules:api:bootJar && exec java -jar modules/api/build/libs/inplay.jar"

check: test test-integration trainer-test

build:
	$(GRADLE_RUN) ./gradlew build

compile:
	$(GRADLE_RUN) ./gradlew compileJava

test:
	$(GRADLE_RUN) ./gradlew test

# Testcontainers 가 podman VM 소켓으로 mongo 를 형제 컨테이너로 띄운다.
# 컨테이너 정리는 @Container 가 하므로 Ryuk 는 끈다.
test-integration:
	podman run --rm \
	  -v $(CURDIR):/app \
	  -v $(GRADLE_CACHE):/home/gradle/.gradle \
	  -v $(PODMAN_SOCK):/var/run/docker.sock \
	  --security-opt label=disable --user 0 $(INTEGRATION_FLAGS) \
	  -e GRADLE_USER_HOME=/home/gradle/.gradle \
	  -e TESTCONTAINERS_RYUK_DISABLED=true \
	  -e TESTCONTAINERS_HOST_OVERRIDE=$(TESTCONTAINERS_HOST_OVERRIDE) \
	  -w /app $(GRADLE_IMAGE) ./gradlew :modules:ingest:integrationTest

# ADR-009 실 KBO fetch 검증. Chromium 포함 이미지에서 KBO_LIVE=1 로 KboHeadlessLiveTest 만 실행.
# GRADLE_USER_HOME 으로 캐시 볼륨 공유. 폴링 1회, 수집 데이터 미커밋.
test-headless:
	podman run --rm \
	  -v $(CURDIR):/app \
	  -v $(GRADLE_CACHE):/home/gradle/.gradle \
	  -e GRADLE_USER_HOME=/home/gradle/.gradle \
	  -e KBO_LIVE=1 \
	  -w /app $(PLAYWRIGHT_IMAGE) \
	  ./gradlew :modules:collector:test --tests 'com.inplay.collector.kbo.KboHeadlessLiveTest'

# 저장소 루트를 마운트한다 — trainer 테스트가 Java 쪽 정의(팀 코드, 공유 fixture)를 읽는다.
trainer-test:
	$(TRAINER_RUN) -v $(CURDIR):/app:ro $(UV_IMAGE) \
	  sh -c "uv sync --locked && uv run --no-sync ruff check . && uv run --no-sync pytest -p no:cacheprovider"

replay:
	$(TRAINER_RUN) -v $(CURDIR):/app $(UV_IMAGE) \
	  sh -c "uv sync --locked && uv run --no-sync python -u replay.py"
	$(MAKE) benchmark

benchmark:
	./scripts/podman-gradle.sh :modules:ml-inference:test --tests '*ParityTest' --rerun

tasks:
	$(GRADLE_RUN) ./gradlew tasks

clean:
	$(GRADLE_RUN) ./gradlew clean

shell:
	podman run --rm -it \
	  -v $(CURDIR):/app \
	  -v $(GRADLE_CACHE):/home/gradle/.gradle \
	  -w /app $(GRADLE_IMAGE) bash

mongo-up:
	podman compose -f $(COMPOSE_FILE) up -d

mongo-down:
	podman compose -f $(COMPOSE_FILE) down

mongo-logs:
	podman compose -f $(COMPOSE_FILE) logs -f mongo
