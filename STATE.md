# inplay — 현재 상태 (2026-12-25)

> 앞으로 할 일은 `HANDOFF.md`, 전체 흐름은 `WORKFLOW.md`, 기술은 `SPEC.md`.

## 한 줄

W6까지 코드가 있고 빌드·테스트·실행이 된다. **KBO robots.txt 전체 차단(2026-12-15)으로 일정 수집을 껐고(ADR-015), 새 출처가 정해질 때까지 새 경기 데이터가 들어오지 않는다.**

## 모듈

| 모듈 | 상태 |
|---|---|
| core | 도메인 record |
| collector | HTTP·headless 수집, 일정 파서, robots(RFC 9309), 호출 간격 제한. 기본 꺼짐 |
| ingest | game / live_event / season_journal / user 저장. 통합 테스트 있음 |
| ml-inference | ONNX 추론 3종. 학습된 모델이 없어 parity 테스트 3개는 skip |
| decision | WPA(RE24+WE), 결정적 순간 판정, 알림 정책 |
| notify | Discord 전송과 문구 |
| journal | Notion 시즌 일지 |
| api | 스케줄러, 대시보드, 인증. `make dev`로 실행 |
| python/trainer | uv 프로젝트. 승률·결정적 순간·투수 한계 학습과 ONNX 변환 |

## 테스트 (`make check`)

- Java 단위 316개: 통과 312, skip 4 (모델 없는 parity 3, KBO 라이브 1)
- ingest 통합 14개 통과 (Testcontainers MongoDB)
- trainer 35개 통과, ruff 오류 0

CI(`.github/workflows/ci.yml`)도 같은 세 묶음을 돌린다.

## 막힌 것

1. **일정 데이터 출처 없음** — KBO 승인 또는 새 출처 ADR 필요. 이게 풀려야 브리핑·대시보드·일지에 새 경기가 나온다.
2. **ONNX 모델 없음** — 학습 CSV가 필요하다. 그동안 브리핑과 대시보드는 승률 없이 나온다.
3. **실시간 이벤트 수집 없음** — `LiveEventClutchProcessor.process`를 부르는 코드가 없어 결정적 순간 알림은 나가지 않는다.
4. **Notion 일지** — `season_journal` DB와 키 설정 필요.

## 주차 진척

| 주 | 코드 | 데이터·운영 |
|---|---|---|
| W1 골격·수집 | 완료 | 출처 차단으로 중단 |
| W2 브리핑·승률 | 완료 | 모델 학습 전 |
| W3 실시간·WPA | WPA 완료, 이벤트 수집 없음 | 출처 필요 |
| W4 결정적 순간 알림 | 판정·정책 완료 | 라벨링과 threshold 조정 전 |
| W5 투수 한계 | 스켈레톤 | 학습 전 |
| W6 일지·사용자 | 일지·user·API key 완료, SportAdapter 없음 | Notion DB 전 |
| W7~W8 | 시작 전 | - |
