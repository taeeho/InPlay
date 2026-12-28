# inplay — 현재 상태 (2026-12-28)

> 앞으로 할 일은 `HANDOFF.md`, 전체 흐름은 `WORKFLOW.md`, 기술은 `SPEC.md`.

## 합성 경기 리플레이

```bash
make replay
```

시드 42로 합성 900경기, 69,501타석, 선발 투구 119,397개를 만들었다. 같은 환경에서 재실행해 CSV 7개, 지표 JSON, ONNX 3개와 표본 JSON 3개의 SHA-256 일치를 확인했다. KBO 실측 데이터는 사용하지 않았다. 일정 수집은 계속 꺼져 있다([ADR-015](docs/adr/ADR-015-kbo-source-suspended.md)).

| 예측 대상 | 학습 / 검증 / 테스트 | 테스트 Brier 기준 → ONNX | LogLoss 기준 → ONNX | ROC-AUC 기준 → ONNX |
|---|---:|---:|---:|---:|
| 홈 승리 | 489 / 169 / 170 | 0.2471 → 0.1642 | 0.6873 → 0.5070 | 0.5 → 0.8354 |
| 결정적 순간 | 41,757 / 13,827 / 13,917 | 0.0694 → 0.0588 | 0.2665 → 0.2189 | 0.5 → 0.7874 |
| 다음 타자 출루 | 1,080 / 360 / 360 | 0.2328 → 0.2286 | 0.6584 → 0.6490 | 0.5 → 0.5825 |

날짜순으로 108일 학습, 36일 검증, 36일 테스트했다. 고정 기준선은 학습 표본의 양성 비율이다. Brier와 LogLoss는 확률 예측의 오차로 낮을수록 좋다. 투수 모델의 개선 폭은 작고 결정적 순간은 합성 규칙으로 만든 라벨이다. [분할 날짜·검증 수치·학습 설정](modules/ml-inference/src/main/resources/models/synthetic/v1/model_card.md)

## JVM 추론 실측

| ONNX | 비교 표본 | 원본 Python ↔ JVM 최대 절대 오차 | p50 | p95 |
|---|---:|---:|---:|---:|
| winprob | 8 | 5.98e-8 | 5.917 µs | 6.458 µs |
| clutch | 86 | 1.21e-7 | 7.791 µs | 14.375 µs |
| pitcher_limit | 5 | 2.98e-8 | 60.875 µs | 74.000 µs |

- `make replay` 마지막 단계인 `make benchmark` 단독 실행도 가능하다. 위 수치는 2026-12-28의 한 번의 측정값이다. Podman Linux arm64, 4 vCPU, 메모리 4 GiB, Temurin 21.0.5, ONNX Runtime Java 1.19.2 CPU 환경이다.
- 모델별 세션 하나를 재사용하고 입력을 순환한다. 단일 호출 스레드에서 1,000회 워밍업 후 5,000회 `predict`를 `System.nanoTime()`으로 재고 오름차순 2,500번째와 4,750번째를 기록한다. 텐서 생성·추론·결과 해제까지 포함한다. 모델 로딩, 입력 특성 계산, HTTP·DB는 제외한다. 호스트 부하에 따라 수치는 달라진다.
- 테스트는 모델 해시와 변환 전 LightGBM·PyTorch의 확률을 확인한다. 파일 누락이나 절대 오차 1e-4 초과 시 실패한다. 지연 시간에는 합격 기준을 두지 않는다.

## 모듈

| 모듈 | 상태 |
|---|---|
| core | 도메인 record |
| collector | HTTP·headless 수집, 일정 파서, robots(RFC 9309), 호출 간격 제한. 기본 꺼짐 |
| ingest | game / live_event / season_journal / user 저장. 통합 테스트 있음 |
| ml-inference | 합성 모델 3종과 JVM 출력 일치 검사 활성화 |
| decision | WPA(RE24+WE), 결정적 순간 판정, 알림 정책 |
| notify | Discord 전송과 문구 |
| journal | Notion 시즌 일지 |
| api | 스케줄러, 대시보드, 인증. `make dev`로 실행 |
| python/trainer | uv 프로젝트. 승률·결정적 순간·투수 한계 학습과 ONNX 변환 |

## 테스트 (`make check`)

- Java 단위 320개 중 319개 통과. ONNX 3개와 더블헤더 회귀 2개 포함. KBO 라이브 1개만 skip
- ingest 통합 15개 통과 (Testcontainers MongoDB)
- trainer 41개 통과, ruff 오류 0

CI(`.github/workflows/ci.yml`)는 위 세 묶음과 `make replay`를 실행하도록 설정했다.

## 막힌 것

1. **일정 데이터 출처 없음** — KBO 승인 또는 새 출처 ADR 필요. 이게 풀려야 브리핑·대시보드·일지에 새 경기가 나온다.
2. **운영 모델 미검증** — 합성 모델은 `models/synthetic/v1`에 분리했다. 허가된 경기 기록으로 평가하기 전에는 기본 브리핑과 대시보드에 승률을 표시하지 않는다.
3. **실시간 이벤트 수집 없음** — `LiveEventClutchProcessor.process`를 부르는 코드가 없어 결정적 순간 알림은 나가지 않는다.
4. **Notion 일지** — `season_journal` DB와 키 설정 필요.

## 주차 진척

| 주 | 코드 | 데이터·운영 |
|---|---|---|
| W1 골격·수집 | 완료 | 출처 차단으로 중단. 파서는 불완전한 대진의 단일 경기 ID 합성을 보류 |
| W2 브리핑·승률 | 완료 | 합성 학습 완료 |
| W3 실시간·WPA | WPA 완료, 이벤트 수집 없음 | 출처 필요 |
| W4 결정적 순간 알림 | 판정·정책 완료 | 합성 학습 완료. 사람 라벨과 임계값 검증 전 |
| W5 투수 한계 | LSTM·ONNX 완료 | 합성 학습 완료. 실제 투구 검증 전 |
| W6 일지·사용자 | 일지·user·API key 완료, SportAdapter 없음 | Notion DB 전 |
| W7~W8 | 시작 전 | - |
