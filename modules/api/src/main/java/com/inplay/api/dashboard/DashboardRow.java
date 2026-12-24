package com.inplay.api.dashboard;

import com.inplay.core.domain.game.Game;
import com.inplay.core.domain.game.GameStatus;
import com.inplay.core.domain.team.KboTeam;
import java.time.LocalDate;

/** @param homeWinProbability 예측이 없으면 null */
public record DashboardRow(
        LocalDate date,
        KboTeam homeTeam,
        KboTeam awayTeam,
        GameStatus status,
        int homeScore,
        int awayScore,
        Double homeWinProbability) {

    public static DashboardRow of(Game g, Double homeWinProbability) {
        return new DashboardRow(
                g.date(),
                g.homeTeam(),
                g.awayTeam(),
                g.status(),
                g.score().home(),
                g.score().away(),
                homeWinProbability);
    }

    public boolean hasScore() {
        return status == GameStatus.FINAL || status == GameStatus.LIVE;
    }

    public boolean isCalledOff() {
        return status == GameStatus.CANCELED || status == GameStatus.POSTPONED;
    }
}
