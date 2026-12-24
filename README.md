# inplay — KBO 동반시청 도우미

응원팀 기준으로 KBO 경기 전 브리핑, 결정적 순간 알림, 시즌 일지를 만드는 개인용 서버. 본인과 친구 5~10명이 쓰는 규모를 가정한다. 티켓 매크로나 베팅 도구가 아니다.

> **KBO 일정 수집은 중단 상태다.** 2026-12-15에 KBO 공식 사이트 robots.txt가 전체 차단으로 바뀌어 기본으로 꺼 두었다([ADR-015](docs/adr/ADR-015-kbo-source-suspended.md)). 새 데이터 출처가 정해질 때까지 앱은 이미 저장된 경기만 보여 준다.

## 구현 상태

| 기능 | 상태 |
|---|---|
| 일정·결과 수집 (Playwright/HTTP + jsoup, robots 확인, 호출 간격 제한) | 구현됨, 출처 문제로 꺼 둠 |
| 매일 08:00 Discord 브리핑 | 구현됨. 승률은 학습한 모델이 있어야 나온다 |
| 웹 대시보드 (오늘 경기, 최근 7일) | 구현됨 |
| 매일 23:30 Notion 시즌 일지 | 구현됨. Notion DB와 키 설정 필요 |
| 결정적 순간 감지와 Discord 알림 | 판정·알림 로직만 구현됨. 실시간 이벤트 수집이 없어 호출되지 않는다 |
| 승률(LightGBM)·결정적 순간(LightGBM)·투수 한계(LSTM) 모델 | 학습·ONNX 변환·Java 추론 코드만 있음. 학습된 모델은 아직 없다 |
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

개인 학습·포트폴리오 용도이며 외부에 배포하지 않는다.
