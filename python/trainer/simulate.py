"""외부 데이터 없이 한 시즌을 생성한다. event_seq는 한 경기 안에서 타석 순서다."""
from dataclasses import dataclass, field
from datetime import date, timedelta
from math import erf, sqrt
from random import Random

import pandas as pd

from clutch import data_schema as clutch
from pitcher_limit import data_schema as pitcher
from win_prob import data_schema as win

SEED = 42
DAYS = 180
SPEED = (150, 147, 145, 143, 137, 126, 133, 135)


def advance(bases: int, play: str) -> tuple[int, int]:
    """주자 비트 1·2·4 = 1·2·3루. 반환값은 새 주자 상태와 득점."""
    if play == "OUT":
        return bases, 0
    if play == "BB":
        moved = bases | (bases + 1)  # 밀려나는 주자만 진루
    else:
        distance = {"1B": 1, "2B": 2, "HR": 4}[play]
        moved = (bases << distance) | (1 << (distance - 1))
    return moved & 7, (moved >> 3).bit_count()


def expectancy(margin, inning, bottom, outs, bases, over):
    if over:
        return 0.5 if margin == 0 else float(margin > 0)
    # 남은 공격 횟수와 득점권 주자를 반영한 정규근사. 미래 타석 결과는 쓰지 않는다.
    halves = 2 * (9 - inning) + (not bottom)
    potential = (3 - outs) / 3 * (0.5 + 0.4 * bases.bit_count() + 0.2 * (bases >> 1).bit_count())
    lead = margin + (potential if bottom else 0.5 - potential)
    return 0.5 * (1 + erf(lead / sqrt(2 * max(1, halves + (outs < 3)))))


@dataclass
class Staff:
    outing: str
    quality: float
    cutoff: int
    count: int = 0
    relief: bool = False
    pending: list = field(default_factory=list)

    def face(self, rng, offense, inning, outs, bases, lineup, seq, pitches):
        # 선발은 사전에 뽑은 투구수에 도달한 뒤 한 타자를 더 상대한다.
        last = self.count >= self.cutoff
        current = []
        for _ in range(rng.randint(2, 6)):
            self.count += 1
            fatigue = min(1.0, max(0, self.count - 45) / 55)
            kind = rng.randrange(8)
            speed = round(SPEED[kind] + 6 * self.quality - 9 * fatigue + rng.uniform(-2, 2))
            current.append((self.outing, self.outing, self.count, speed, kind, inning, outs,
                            bases.bit_count(), lineup, seq))

        reach = 0.30 + offense - 0.09 * self.quality + 0.17 * fatigue
        play = rng.choices(("BB", "1B", "2B", "HR"), (25, 48, 18, 9))[0] if rng.random() < reach else "OUT"
        if not self.relief:
            # 직전 타석의 투구에만 이번 타석 결과를 붙인다. 마지막 타석은 입력에 없다.
            pitches.extend((*pitch, int(play != "OUT")) for pitch in self.pending)
            self.pending = current
        if last:
            self.relief = True
            self.count = 0
            self.cutoff = 35
            self.quality = rng.uniform(-1, 1)
        return play


def simulate_game(rng, day, home, away, strength):
    game_id = f"{day:%Y%m%d}_{away}_{home}"
    # 공격 순서(초·말)로 상대 투수진을 찾는다.
    staff = [Staff(f"{game_id}_{team}", rng.uniform(-1, 1), rng.randint(30, 100))
             for team in (home, away)]
    scores = [0, 0]
    lineup = [1, 1]
    events, pitches = [], []
    before = 0.5

    for inning in range(1, 10):
        for bottom, team in enumerate((away, home)):
            outs = bases = 0
            offense = strength[team] - strength[(home, away)[bottom]] + 0.012 * bottom
            while outs < 3:
                seq = len(events)
                play = staff[bottom].face(rng, offense, inning, outs, bases, lineup[bottom], seq, pitches)
                lineup[bottom] = lineup[bottom] % 9 + 1
                bases, runs = advance(bases, play)
                scores[bottom] += runs
                outs += play == "OUT"
                if outs == 3:
                    bases = 0
                margin = scores[1] - scores[0]
                if bottom:
                    over = inning == 9 and (margin > 0 or outs == 3)
                else:
                    over = inning == 9 and outs == 3 and margin > 0
                after = expectancy(margin, inning, bottom, outs, bases, over)
                # 주관적 관심도의 대용 라벨. 접전 후반의 큰 변화일수록 뽑힐 가능성이 높다.
                interest = 0.01 + min(0.94, 4 * abs(after - before) * inning / 9)
                label = int(rng.random() < interest)
                events.append((game_id, seq, after, before, inning, abs(margin), bases.bit_count(),
                               outs, label, bottom, bases, play, scores[1], scores[0]))
                before = after
                if over:
                    game = (day.year, day.isoformat(), home, away, scores[1], scores[0], game_id)
                    return game, events, sorted(pitches, key=lambda row: row[-2])


def simulate(days=DAYS, seed=SEED):
    rng = Random(seed)
    teams = sorted(win.KBO_TEAM_CODES)
    rng.shuffle(teams)
    strength = {team: (i - 4.5) * 0.013 for i, team in enumerate(teams)}
    games, events, pitches = [], [], []
    for offset in range(days):
        day = date(2026, 3, 28) + timedelta(days=offset)
        rng.shuffle(teams)
        for home, away in zip(teams[::2], teams[1::2], strict=True):
            game, plays, throws = simulate_game(rng, day, home, away, strength)
            games.append(game)
            events.extend(plays)
            pitches.extend(throws)

    return (
        pd.DataFrame(games, columns=(*win.REQUIRED_COLUMNS, "game_id")),
        pd.DataFrame(events, columns=(*clutch.REQUIRED_COLUMNS, "bottom", "bases", "play",
                                     "home_score", "away_score")),
        pd.DataFrame(pitches, columns=(*pitcher.REQUIRED_COLUMNS[:-1], "event_seq", "allowed_baserunner")),
    )
