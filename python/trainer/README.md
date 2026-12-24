# inplay/python/trainer

학습 전용 Python 코드. 운영 코드는 두지 않고, 산출물(`*.onnx`)만 Java 모듈에 commit 한다.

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

산출물은 `modules/ml-inference/src/main/resources/models/v1/`에 메트릭·학습 데이터·하이퍼파라미터를 적은 `model_card.md`와 함께 commit 한다. 모델과 샘플 파일이 있으면 Java parity 테스트가 켜져 Python과 Java 추론이 1e-4 안에서 같은지 확인한다.

## 규칙

- 학습 코드를 Java로 옮기지 않는다 (ONNX 경계 유지).
- 승률 feature 정의를 바꿀 때는 Java `WinProbabilityFeatureBuilder`와 공유 정답 `modules/decision/src/test/resources/winprob_feature_cases.json`을 함께 바꾼다.
- 원본 데이터와 `runs/`는 commit 하지 않는다.
