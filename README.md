# inplay — KBO 동반시청 도우미

경기 전 홈 승률을 예측하고 경기 중 결정적 순간과 투수의 다음 타자 출루 위험을 계산한다. Python에서 학습한 세 모델을 Java 21에서 ONNX Runtime으로 실행한다.

```bash
make replay
```

Podman과 Make로 **합성 900경기 생성 → 시간순 학습·검증·테스트 → ONNX 변환 → JVM 출력 비교·지연 측정**을 재현한다. 첫 실행은 이미지와 의존성을 내려받는다. 경기 사이트에 접속하지 않는다.

| 예측 대상 | 테스트 표본 | Brier 기준선 → 모델 | ROC-AUC | Python ↔ JVM 최대 오차 | JVM p95 |
|---|---:|---:|---:|---:|---:|
| 홈 승리 | 170경기 | 0.2471 → **0.1642** | 0.8354 | 5.98e-8 | 6.458 µs |
| 결정적 순간 | 13,917타석 | 0.0694 → **0.0588** | 0.7874 | 1.21e-7 | 14.375 µs |
| 다음 타자 출루 | 360등판 | 0.2328 → **0.2286** | 0.5825 | 2.98e-8 | 74.000 µs |

**합성 시즌 평가다.** 실제 KBO 예측력은 검증하지 않았다. 날짜순 60/20/20으로 나누고 학습 구간의 양성 비율을 고정 기준선으로 썼다. Brier는 예측 확률과 결과의 평균 제곱 오차로 낮을수록 좋다. ROC-AUC는 양성을 음성보다 높게 평가하는 능력으로 기준선은 0.5다.

JVM은 원본 Python 출력 99건과 비교했다. p95는 워밍업 후 단건 5,000회 중 95%가 끝난 시간이다. [모델 카드와 검증 지표](modules/ml-inference/src/main/resources/models/synthetic/v1/model_card.md) · [측정 방법과 p50](STATE.md) · [리플레이 파일 읽기](python/trainer/README.md)

> **KBO 일정 수집 중단** · robots.txt 전체 차단으로 수집을 껐다([ADR-015](docs/adr/ADR-015-kbo-source-suspended.md)). 실제 서비스는 저장된 경기만 보여 주며 합성 모델은 기본 브리핑·알림에서 분리했다.

## 구현 상태

| 기능 | 상태 |
|---|---|
| 일정·결과 수집 (Playwright/HTTP + jsoup, robots 확인, 호출 간격 제한) | 구현됨, 출처 문제로 꺼 둠 |
| 매일 08:00 Discord 브리핑 | 구현됨. 승률은 운영 모델이 있어야 나온다 |
| 웹 대시보드 (오늘 경기, 최근 7일) | 구현됨 |
| 매일 23:30 Notion 시즌 일지 | 구현됨. Notion DB와 키 설정 필요 |
| 결정적 순간 감지와 Discord 알림 | 판정·알림 로직만 구현됨. 실시간 이벤트 수집이 없어 호출되지 않는다 |
| 승률(LightGBM)·결정적 순간(LightGBM)·투수 한계(LSTM) 모델 | 합성 모델 3개와 Java 추론 검증 완료. 실측 데이터 평가 전 |
| 비시즌 다른 종목 전환, 뉴스 요약 | 예정 |

## 기술 스택

- Java 21, Spring Boot 3.3 (MVC + virtual thread), Gradle 멀티모듈 8개
- MongoDB 7 (timeseries 컬렉션)
- Python(PyTorch, LightGBM) 학습 → ONNX → ONNX Runtime Java 추론
- Thymeleaf + HTMX 대시보드, Discord webhook, Notion API
- 빌드와 실행은 모두 Podman 컨테이너

모듈 구성과 데이터 흐름은 [WORKFLOW.md](WORKFLOW.md), 기술 선택은 [SPEC.md](SPEC.md)에 있다.

## 실행

Podman, podman-compose, Make가 필요하다. 호스트에 Java나 Gradle을 설치하지 않는다.

```bash
brew install podman podman-compose && podman machine init && podman machine start   # 처음 한 번
make setup           # git hook 켜기 (clone 마다 한 번)
cp .env.example .env # 선택: Discord webhook, Notion 키 등을 채운다
make mongo-up        # MongoDB
make dev             # http://127.0.0.1:8080  (포트 변경: make dev PORT=9000)
```

대시보드 기본 계정은 `dev` / `dev`이고 `.env`의 `INPLAY_DASHBOARD_USER`, `INPLAY_DASHBOARD_PASSWORD`로 바꾼다. 앱과 MongoDB 포트는 `127.0.0.1`에만 열린다.

webhook이나 Notion 키를 채운 `.env`로 실행하면 정해진 시각에 실제로 전송된다. 끄려면 `INPLAY_BRIEF_SCHEDULER_ENABLED=false`, `INPLAY_JOURNAL_SCHEDULER_ENABLED=false`를 넣는다.

## 테스트

```bash
make benchmark         # 재학습 없이 JVM 출력 비교와 지연 측정
make check             # 아래 셋 전부
make test              # Java 단위 테스트
make test-integration  # 실제 MongoDB(Testcontainers)로 ingest 테스트
make trainer-test      # Python lint + 테스트 (첫 실행은 PyTorch 등을 내려받는다)
```

모듈 하나만: `./scripts/podman-gradle.sh :modules:core:test`. 나머지 명령은 `make help`.

의존성 캐시는 podman volume `inplay-gradle-cache`, `inplay-uv-cache`에 쌓인다.

## 합법 안전선

- robots.txt 준수, User-Agent 명시, 분당 1회 이하 요청 (경기 중 30초)
- 매크로, 자동 구매, 자동 로그인, 비공개 페이지 접근 금지
- 수집 데이터 재배포 금지
- 새 외부 출처는 약관과 robots.txt를 사람이 확인하고 ADR을 쓴 뒤에만 추가

## 문서

[STATE.md](STATE.md) 현재 상태 · [HANDOFF.md](HANDOFF.md) 다음 할 일 · [docs/PLAN.md](docs/PLAN.md) 초기 설계 · [docs/adr/](docs/adr/) 결정 기록

공개 학습·포트폴리오 프로젝트다. 원본 경기 데이터와 개인 설정은 포함하지 않는다.
