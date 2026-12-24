# ADR-015: KBO 공식 source 사용 중단

- Status: Accepted
- Date: 2026-12-24

## Context
KBO robots.txt가 2026-12-15부터 전체를 차단하고 승인 없는 자동 수집을 금지한다.

## Decision
ADR-005에 따라 일정 수집을 기본으로 끄고 라이브 테스트의 robots 우회를 없앤다. 차단을 만나면 재시작 전까지 재시도하지 않는다.

## Consequences
새 경기 데이터가 없다. 재개 조건은 KBO 승인 또는 새 source ADR.
