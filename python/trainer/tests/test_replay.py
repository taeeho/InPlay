import lightgbm as lgb
import numpy as np
import pandas as pd
import pytest

from clutch import data_schema as clutch
from pitcher_limit import data_schema as pitcher
from replay import split_dates
from simulate import SEED, advance, simulate
from win_prob import data_schema as win
from win_prob import export_onnx


@pytest.fixture(scope="module")
def season():
    return simulate(days=5)


def test_deterministic_and_schema_valid(season):
    for data, again, schema in zip(season, simulate(days=5), (win, clutch, pitcher), strict=True):
        pd.testing.assert_frame_equal(data, again, check_exact=True)
        assert not schema.validate(data)
    assert not season[0].equals(simulate(days=5, seed=SEED + 1)[0])


def test_bases_and_forced_advances():
    assert advance(0b110, "BB") == (0b111, 0)
    assert advance(0b111, "BB") == (0b111, 1)
    assert advance(0b101, "2B") == (0b110, 1)
    assert advance(0b111, "HR") == (0, 4)


def test_innings_scores_and_win_expectancy_are_continuous(season):
    games, events, _ = season
    for game in games.itertuples():
        rows = events[events.game_id == game.game_id]
        before = 0.5
        home = away = 0
        inning, bottom, outs = 1, 0, 0
        for seq, row in enumerate(rows.itertuples()):
            assert (row.event_seq, row.inning, row.bottom) == (seq, inning, bottom)
            assert row.we_home_before == before
            before = row.we_home_after
            assert row.bases.bit_count() == row.runners_on
            assert row.score_margin_abs == abs(row.home_score - row.away_score)
            assert row.home_score >= home and row.away_score >= away
            assert row.away_score == away if bottom else row.home_score == home
            home, away = row.home_score, row.away_score
            outs += row.play == "OUT"
            assert row.outs == outs
            if outs == 3:
                assert row.bases == 0
                inning, bottom, outs = inning + bottom, 1 - bottom, 0
        assert (home, away) == (game.home_score, game.away_score)
        assert rows.iloc[-1].inning == 9
        assert before == (0.5 if home == away else float(home > away))


def test_pitch_labels_refer_to_next_batter_not_current_or_other_team(season):
    _, events, pitches = season
    for outing, group in pitches.groupby("outing_id"):
        game, fielding = outing.rsplit("_", 1)
        bottom = int(game.split("_")[1] == fielding)
        batters = events[(events.game_id == game) & (events.bottom == bottom)]
        labels = batters.set_index("event_seq").play.shift(-1)
        assert group.pitch_seq.tolist() == list(range(1, len(group) + 1))
        following = group.event_seq.map(labels)
        assert following.notna().all()
        assert group.allowed_baserunner.eq(following != "OUT").all()
        assert group.event_seq.max() < batters.event_seq.max()


def test_same_day_games_and_both_outings_stay_together(season):
    games, events, pitches = season
    val, test = split_dates(games)
    assert [val, test] == ["2026-03-31", "2026-04-01"]
    for boundary in (val, test):
        prior = set(games[games.date < boundary].game_id)
        key = boundary.replace("-", "")
        assert set(events[events.game_id < key].game_id) == prior
        assert set(pitches[pitches.outing_id < key].outing_id.str.rsplit("_", n=1).str[0]) == prior


def test_float32_split_rounding_preserves_lightgbm_branch(tmp_path):
    # 인접한 float32 두 값의 중간점은 큰 쪽으로 반올림된다.
    high = np.float32(0.5)
    low = np.nextafter(high, np.float32(0))
    x = np.zeros((80, 7), dtype=np.float32)
    x[:40, 0], x[40:, 0] = low, high
    model = lgb.LGBMClassifier(n_estimators=1, num_leaves=2, verbosity=-1)
    model.fit(x, np.repeat([0, 1], 40))
    path = tmp_path / "booster.txt"
    model.booster_.save_model(str(path))
    sample = export_onnx.export(path, tmp_path / "test.onnx", tmp_path / "sample.json",
                                sample_input=x, keep=slice(39, 41))
    assert sample["verified_rows"] == 80
    assert sample["max_abs_error"] < 1e-4
    left, right = sample["onnx_proba_class1"]
    assert left < 0.5 < right
