package com.inplay.ingest.game;

import com.inplay.core.domain.game.Game;
import com.inplay.core.domain.game.GameStatus;
import com.inplay.core.domain.team.KboTeam;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public class GameIngestService {

    private final GameRepository repository;

    public GameIngestService(GameRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository required");
    }

    public int upsertAll(List<Game> games) {
        Objects.requireNonNull(games, "games required");
        int count = 0;
        for (Game game : games) {
            upsert(game);
            count++;
        }
        deleteReplacedSchedules(games);
        return count;
    }

    /**
     * 예정 경기 ID 는 합성값이라 더블헤더 편성 등으로 바뀔 수 있다. 이번 배치에 나온 대진에 한해
     * 배치에 없는 ID 의 예정 문서를 지운다. 끝난 경기는 지우지 않는다.
     */
    private void deleteReplacedSchedules(List<Game> games) {
        Map<Matchup, List<String>> idsByMatchup = games.stream().collect(Collectors.groupingBy(
                g -> new Matchup(g.date(), g.homeTeam(), g.awayTeam()),
                Collectors.mapping(g -> g.id().value(), Collectors.toList())));
        idsByMatchup.forEach((m, ids) ->
                repository.deleteByDateAndHomeTeamAndAwayTeamAndStatusAndGameIdNotIn(
                        m.date(), m.home().code(), m.away().code(), GameStatus.SCHEDULED.name(), ids));
    }

    private record Matchup(LocalDate date, KboTeam home, KboTeam away) {}

    public GameDocument upsert(Game game) {
        Objects.requireNonNull(game, "game required");
        GameDocument incoming = GameMapper.toDocument(game);
        return repository.findByGameId(game.id().value())
                .map(existing -> repository.save(incoming.withId(existing.id())))
                .orElseGet(() -> repository.save(incoming));
    }
}
