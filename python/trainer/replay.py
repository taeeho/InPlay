"""합성 시즌을 날짜로 분할해 학습하고 내보낸 ONNX로 검증·테스트 구간을 재생한다."""
import json
from pathlib import Path

import numpy as np
import onnxruntime as ort
import torch
from sklearn.metrics import brier_score_loss, log_loss, roc_auc_score

from clutch import export_onnx as clutch_export
from clutch import features as clutch_features
from clutch import train_lgbm as clutch_train
from pitcher_limit import export_onnx as pitcher_export
from pitcher_limit import features as pitcher_features
from pitcher_limit import train_lstm
from simulate import SEED, simulate
from win_prob import export_onnx as win_export
from win_prob import features as win_features
from win_prob import train_lgbm as win_train

RUN = Path("runs/synthetic")
MODELS = Path("../../modules/ml-inference/src/main/resources/models/synthetic/v1")


def split_dates(games):
    days = sorted(games.date.unique())
    return days[len(days) * 6 // 10], days[len(days) * 8 // 10]


def scores(y, p):
    return {
        "brier": brier_score_loss(y, p),
        "log_loss": log_loss(y, p.astype(float)),
        "auc": roc_auc_score(y, p),
    }


def evaluate(name, result, exporter, x, y, n_train, n_val, sample_size):
    if (result.n_train, result.n_holdout) != (n_train, n_val):
        raise ValueError(f"{name}: trainer split does not match calendar")
    model = MODELS / f"{name}.onnx"
    filename = "parity_sample.json" if name == "winprob" else f"{name}_parity_sample.json"
    sample = exporter.export(Path(result.model_path), model, MODELS / filename,
                             sample_input=x[n_train:], keep=slice(n_val, n_val + sample_size))
    session = ort.InferenceSession(str(model), providers=["CPUExecutionProvider"])
    baseline = float(y[:n_train].mean())
    report = {"train": n_train, "positive_rate": baseline,
              "max_abs_error": sample["max_abs_error"]}
    test_start = n_train + n_val
    for split, rows in [("validation", slice(n_train, test_start)), ("test", slice(test_start, None))]:
        labels = y[rows]
        out = session.run(None, {"input": x[rows]})[-1]
        proba = out[:, 1] if out.ndim == 2 else out
        report[split] = {
            "n": len(labels),
            "baseline": scores(labels, np.full(len(labels), baseline)),
            "onnx": scores(labels, proba),
        }
    print(name, json.dumps(report))
    return report


def run():
    torch.set_num_threads(1)
    torch.use_deterministic_algorithms(True)
    games, events, pitches = simulate()
    validation, test = split_dates(games)
    print(f"seed={SEED} games={len(games)} events={len(events)} pitches={len(pitches)}")
    print(f"train < {validation} <= validation < {test} <= test")
    RUN.mkdir(parents=True, exist_ok=True)
    report = {}
    # 기존 trainer의 마지막 holdout을 검증용으로 사용한다. 테스트 날짜는 CSV에서 제외한다.
    val_key, test_key = validation.replace("-", ""), test.replace("-", "")
    for name, df, dates in [("games", games, games.date), ("events", events, events.game_id),
                            ("pitches", pitches, pitches.outing_id)]:
        cutoff = test if name == "games" else test_key
        df[dates < cutoff].to_csv(RUN / f"{name}.csv", index=False)
        df[dates >= cutoff].to_csv(RUN / f"test_{name}.csv", index=False)

    # 매 경기 직전까지 관측한 결과만 사용한다. 무승부는 이력에 남기고 평가에서 뺀다.
    wins = win_features.build_features(games).dropna(subset=["label"])
    train_n = int((wins.date < validation).sum())
    val_n = int((wins.date < test).sum()) - train_n
    win = win_train.train(RUN / "games.csv", RUN, holdout_size=val_n, n_estimators=45,
                          num_leaves=5, seed=SEED)
    x = wins[list(win_features.FEATURE_COLUMNS)].to_numpy(np.float32)
    report["winprob"] = evaluate("winprob", win, win_export, x, wins.label.to_numpy(int),
                                 train_n, val_n, 8)

    plays = clutch_features.build_features(events)
    train_n = int((plays.game_id < val_key).sum())
    val_n = int((plays.game_id < test_key).sum()) - train_n
    ratio = ((games.date >= validation) & (games.date < test)).sum() / (games.date < test).sum()
    clutch = clutch_train.train(RUN / "events.csv", RUN, holdout_ratio=ratio,
                                n_estimators=65, seed=SEED)
    x = plays[list(clutch_features.FEATURE_COLUMNS)].to_numpy(np.float32)
    first = plays.game_id.iloc[train_n + val_n]
    replay = plays.game_id == first
    report["clutch"] = evaluate("clutch", clutch, clutch_export, x, plays.clutch.to_numpy(),
                                train_n, val_n, int(replay.sum()))
    print(f"Replay {first} (top=0 / bottom=1)")
    sample = json.loads((MODELS / "clutch_parity_sample.json").read_text())
    timeline = events[replay].assign(p_clutch=sample["onnx_proba_class1"])
    timeline.to_csv(RUN / "replay.csv", index=False)
    print(timeline.nlargest(5, "p_clutch").sort_values("event_seq")[
        ["event_seq", "inning", "bottom", "play", "outs", "bases", "home_score",
         "away_score", "we_home_after", "p_clutch"]
    ].to_string(index=False))

    x, y, outings = pitcher_features.build_sequences(pitches)
    train_n = sum(key < val_key for key in outings)
    val_n = sum(key < test_key for key in outings) - train_n
    pitcher = train_lstm.train(RUN / "pitches.csv", RUN, holdout_ratio=val_n / (train_n + val_n),
                               epochs=50, lr=0.01, seed=SEED)
    report["pitcher_limit"] = evaluate("pitcher_limit", pitcher, pitcher_export, x, y,
                                       train_n, val_n, 5)
    (RUN / "metrics.json").write_text(json.dumps(report, indent=2) + "\n")


if __name__ == "__main__":
    run()
