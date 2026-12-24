import json
from pathlib import Path

import pandas as pd
import pytest

from win_prob import features

# Java WinProbabilityFeatureBuilderTest 와 공유하는 정답
CASES = json.loads(
    (Path(__file__).resolve().parents[4]
     / "modules/decision/src/test/resources/winprob_feature_cases.json").read_text()
)


@pytest.mark.parametrize("case", CASES, ids=lambda c: c["name"])
def test_matches_feature_cases_shared_with_java(case):
    target = {**case["target"], "home_score": 0, "away_score": 0}
    games = pd.DataFrame([*case["games"], target]).rename(columns={"home": "home_team", "away": "away_team"})
    games["season"] = 2026

    actual = features.build_features(games).iloc[-1][list(features.FEATURE_COLUMNS)]

    assert list(actual) == pytest.approx(case["expected"], abs=1e-9)
