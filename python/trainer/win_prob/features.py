"""Feature engineering — 경기 시점 직전까지의 통계만 사용 (시간 누설 방지)."""
from __future__ import annotations

from collections import defaultdict
from typing import NamedTuple

import numpy as np
import pandas as pd

FEATURE_COLUMNS: tuple[str, ...] = (
    "home_season_win_rate",
    "away_season_win_rate",
    "home_home_win_rate",
    "away_away_win_rate",
    "home_recent10_win_rate",
    "away_recent10_win_rate",
    "h2h_home_win_rate",
)

RECENT_WINDOW = 10


class _Result(NamedTuple):
    opponent: str
    at_home: bool
    won: bool


def build_features(games: pd.DataFrame) -> pd.DataFrame:
    """경기마다 그 시즌의 이전 날짜 경기만으로 FEATURE_COLUMNS 를 만든다.

    Java WinProbabilityFeatureBuilder 와 같은 정의다: 무승부는 경기 수에 넣되 승으로 세지 않고,
    h2h 는 구장과 무관한 두 팀의 맞대결이며, 같은 날 앞선 경기(더블헤더 1차전)는 쓰지 않는다.

    반환: FEATURE_COLUMNS + label, season, date. 무승부의 label 은 NaN.
    """
    df = games.sort_values(["season", "date"])
    history: dict[str, list[_Result]] = defaultdict(list)
    current_season: int | None = None

    rows = []
    for (season, date), day in df.groupby(["season", "date"]):
        if current_season != season:
            history.clear()
            current_season = season

        for game in day.itertuples():
            home = history[game.home_team]
            away = history[game.away_team]
            margin = int(game.home_score) - int(game.away_score)
            rows.append({
                "home_season_win_rate": _win_rate(home),
                "away_season_win_rate": _win_rate(away),
                "home_home_win_rate": _win_rate([r for r in home if r.at_home]),
                "away_away_win_rate": _win_rate([r for r in away if not r.at_home]),
                "home_recent10_win_rate": _win_rate(home[-RECENT_WINDOW:]),
                "away_recent10_win_rate": _win_rate(away[-RECENT_WINDOW:]),
                "h2h_home_win_rate": _win_rate([r for r in home if r.opponent == game.away_team]),
                "label": np.nan if margin == 0 else int(margin > 0),
                "season": season,
                "date": date,
            })

        for game in day.itertuples():
            margin = int(game.home_score) - int(game.away_score)
            history[game.home_team].append(_Result(game.away_team, True, margin > 0))
            history[game.away_team].append(_Result(game.home_team, False, margin < 0))

    return pd.DataFrame(rows)


def _win_rate(results: list[_Result]) -> float:
    return sum(r.won for r in results) / len(results) if results else 0.5
