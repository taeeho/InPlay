package com.inplay.collector.kbo;

import com.inplay.core.domain.game.Game;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * 한 번 수집한 일정.
 *
 * @param incompleteDates 읽지 못해 버린 행이 있는 날짜. 이 날짜의 {@code games} 는 그날 일정 전체가 아니다.
 */
public record ScheduleBatch(List<Game> games, Set<LocalDate> incompleteDates) {

    public ScheduleBatch {
        games = List.copyOf(games);
        incompleteDates = Set.copyOf(incompleteDates);
    }

    public static ScheduleBatch empty() {
        return new ScheduleBatch(List.of(), Set.of());
    }
}
