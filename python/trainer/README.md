# inplay/python/trainer

학습 전용 Python 코드. 운영 추론은 Java에서 실행한다.

## 오프라인 리플레이

저장소 루트에서 Podman을 켠 뒤 `make replay`를 실행한다. `uv.lock`의 의존성과 컨테이너 이미지는 처음에 내려받아야 한다. 경기 사이트, MongoDB, 사용자 설정은 필요 없다.

1. `simulate.py`가 시드 42로 180일간의 합성 시즌을 만든다. `game_id`는 날짜·원정·홈, `outing_id`는 여기에 수비 팀을 붙인 값이다. 선발 투구와 타석은 경기 내 `event_seq`로 연결된다.
2. `replay.py`가 날짜순으로 60/20/20을 나눈다. 기존 trainer에는 학습·검증 CSV만 넘기고 마지막 검증 구간을 holdout으로 남긴다. 별도로 보관한 테스트 구간에서 ONNX와 학습 양성 비율 기준선을 비교한다.
3. 검증·테스트 전체에서 변환 오차를 확인하고 테스트 표본만 모델과 함께 저장한다. JVM 비교와 지연 측정만 다시 하려면 `make benchmark`를 실행한다.

`runs/synthetic/`의 `games.csv`, `events.csv`, `pitches.csv`는 학습·검증용이고 `test_*.csv`는 테스트용이다. `metrics.json`에는 세 모델의 지표가 있다. `replay.csv`는 첫 테스트 경기 전체에 결정적 순간 확률(`p_clutch`)을 붙인 파일이다. 콘솔에 확률 상위 5개 타석을 경기 순으로 표시한다. `bottom`은 초 0, 말 1이고 `bases`는 점유한 1·2·3루를 각각 1·2·4로 더한 값이다.

재실행 시 합성 모델과 표본을 [synthetic/v1](../../modules/ml-inference/src/main/resources/models/synthetic/v1/model_card.md)에 덮어쓴다. 시드와 CPU 스레드 수를 고정했으며 하드웨어나 라이브러리가 다르면 부동소수점 결과가 달라질 수 있다.

## 구조

```
trainer/
├── win_prob/        # 승률 예측 (LightGBM)
├── clutch/          # 결정적 순간 감지 (LightGBM)
├── pitcher_limit/   # 투수 한계 (LSTM)
├── pyproject.toml
└── uv.lock
```

각 폴더는 `data_schema.py`(입력 CSV 검증) → `features.py` → `train_*.py` → `export_onnx.py` 순서다. `fixtures/`는 테스트용 합성 데이터라 실제 학습에 쓰지 않는다.

## 테스트

저장소 루트에서:

```bash
make trainer-test   # 컨테이너 안에서 ruff + pytest
```

호스트에서 직접 돌리려면 [uv](https://docs.astral.sh/uv/)가 필요하고, macOS는 LightGBM 때문에 `brew install libomp`도 필요하다.

```bash
cd python/trainer
uv sync
uv run pytest
```

## 학습과 내보내기

`python/trainer`에서 실행한다. 데이터 형식은 `win_prob/data_schema.py`에 있다.

```bash
uv run python -m win_prob.train_lgbm --csv <games.csv> --out runs/win_prob/v1
uv run python -m win_prob.export_onnx \
  --booster runs/win_prob/v1/winprob_lgbm.txt \
  --onnx runs/win_prob/v1/winprob.onnx \
  --sample runs/win_prob/v1/parity_sample.json
```

운영 모델 경로는 `modules/ml-inference/src/main/resources/models/v1/`이다. 현재 필수 Java parity 테스트는 합성 모델을 검사한다. 운영 모델을 추가할 때도 모델 카드와 원본 Python 출력 표본을 준비하고 같은 검사를 통과해야 한다.

## 규칙

- 학습 코드를 Java로 옮기지 않는다 (ONNX 경계 유지).
- 승률 feature 정의를 바꿀 때는 Java `WinProbabilityFeatureBuilder`와 공유 정답 `modules/decision/src/test/resources/winprob_feature_cases.json`을 함께 바꾼다.
- 원본 데이터와 `runs/`는 commit 하지 않는다.
