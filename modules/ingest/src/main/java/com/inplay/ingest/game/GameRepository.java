package com.inplay.ingest.game;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

public interface GameRepository extends MongoRepository<GameDocument, String> {

    Optional<GameDocument> findByGameId(String gameId);

    /** 양 끝 포함. 파생 쿼리의 Between 은 $gt/$lt 라 단일 날짜 조회가 항상 비므로 직접 쓴다. */
    @Query("{ 'date': { $gte: ?0, $lte: ?1 } }")
    List<GameDocument> findByDateBetween(LocalDate from, LocalDate to);

    long deleteByDateAndHomeTeamAndAwayTeamAndStatusAndGameIdNotIn(
            LocalDate date, String homeTeam, String awayTeam, String status, Collection<String> gameIds);
}
