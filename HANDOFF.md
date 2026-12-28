# inplay — 다음 할 일

> 현재 상태 → `STATE.md` · 전체 흐름 → `WORKFLOW.md` · 기술 → `SPEC.md` · 초기 설계 → `docs/PLAN.md` · 작업 규칙 → `AGENTS.md`

## 1순위 — 일정 데이터 출처 재결정 (사용자 결정)

KBO robots.txt가 2026-12-15부터 전체 차단이고 승인 없는 자동 수집을 금지한다(ADR-015).

- [ ] KBO에 사용 승인을 문의하거나, 다른 출처의 약관·robots.txt를 사람이 확인하고 새 ADR 작성
- [ ] 정해지면 collector에 반영하고 `INPLAY_COLLECTOR_SCHEDULE_ENABLED=true`
- [ ] 승인 전에는 `make test-headless`를 실행하지 않는다 (robots 확인에서 멈추지만 KBO 서버에 요청은 간다)
- [ ] KBO 재개 시 파서 한계 확인: 페이지가 여는 한 달만 읽는다

## 2순위 — 허가된 실측 데이터로 운영 모델 평가

합성 시즌 학습·JVM 검증은 `make replay`로 재현한다. 운영 모델과 평가 결과는 별도로 관리한다.

- [ ] (사용자) 학습 CSV 준비. 형식은 `python/trainer/win_prob/data_schema.py`
- [ ] 승률 학습 → `models/v1/winprob.onnx` + `parity_sample.json` + `model_card.md` commit → 브리핑·대시보드에 승률 표시
- [ ] 결정적 순간: 5경기 라벨링 → `clutch.onnx` (precision ≥ 0.7)
- [ ] 투수 한계: 투구 데이터 확보 → `pitcher_limit.onnx` (GroupKFold pitcher_id)

## 3순위 — Notion 일지

- [ ] (사용자) `season_journal` DB 생성. 칼럼: 경기(title) / 날짜(date) / 시즌(number) / 결과(select 승·패·무) / 스코어(rich_text)
- [ ] (사용자) `.env`에 `NOTION_API_KEY`, `NOTION_JOURNAL_DATABASE_ID`

## 그다음 코드

- [ ] 실시간 이벤트 수집 → `LiveEventClutchProcessor.process` 연결 (출처 결정 뒤)
- [ ] 알림 중요도 식과 threshold 재검토: 현재 식은 ΔWE를 두 번 곱해 기본 threshold 3.0을 거의 넘지 못한다 (ADR-012)
- [ ] 모델을 넣을 때 취소 경기를 브리핑에서 뺄지 결정
- [ ] `SportAdapter` + K리그 stub (W6 잔여)
- [ ] 사용자별 설정 API와 알림 정책 분기 (W7)
- [ ] 친구 onboarding, 뉴스 요약, 데모, api 컨테이너화 (W8)
- [ ] Spring Boot 4.x 이전 (ADR 먼저. 3.x는 OSS 지원 종료)

## 사용자 결정이 필요한 것

- [ ] 수집 재개 전에 User-Agent에 공개용 연락처를 추가할지 결정
- [ ] 공개된 git 이력의 AI trailer·개인 메일 정정 여부 (이력 재작성 + force push)
