package com.inplay.api.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.inplay.collector.kbo.KboScheduleParser;
import com.inplay.collector.kbo.ScheduleBatch;
import com.inplay.collector.kbo.ScheduleSource;
import com.inplay.core.domain.game.Game;
import com.inplay.core.domain.game.GameStatus;
import com.inplay.core.domain.game.Score;
import com.inplay.core.domain.id.GameId;
import com.inplay.core.domain.team.KboTeam;
import com.inplay.ingest.game.GameIngestService;
import com.inplay.ingest.game.GameRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ScheduleCollectorServiceTest {

    @Mock ScheduleSource source;
    @Mock GameIngestService ingestService;

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);
    private static final int WINDOW = 7;

    private ScheduleCollectorService newService() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant(), ZoneId.of("Asia/Seoul"));
        return new ScheduleCollectorService(source, ingestService, WINDOW, clock);
    }

    private static Game game(String id, KboTeam home, KboTeam away) {
        return new Game(new GameId(id), TODAY, home, away, GameStatus.SCHEDULED, new Score(0, 0));
    }

    @Test
    void fetchesWindowAroundTodayAndUpserts() {
        ScheduleCollectorService svc = newService();
        List<Game> games = List.of(game("20260520HHLG", KboTeam.HH, KboTeam.LG));
        when(source.fetchSchedule(TODAY.minusDays(WINDOW), TODAY.plusDays(WINDOW)))
                .thenReturn(new ScheduleBatch(games, Set.of()));
        when(ingestService.upsertAll(games, Set.of())).thenReturn(1);

        int upserted = svc.collectToday();

        assertThat(upserted).isEqualTo(1);
        verify(ingestService).upsertAll(games, Set.of());
    }

    @Test
    void skipsUpsertWhenNoGames() {
        ScheduleCollectorService svc = newService();
        when(source.fetchSchedule(any(), any())).thenReturn(ScheduleBatch.empty());

        int upserted = svc.collectToday();

        assertThat(upserted).isZero();
        verify(ingestService, never()).upsertAll(any(), any());
    }

    @Test
    void propagatesUpsertCount() {
        ScheduleCollectorService svc = newService();
        List<Game> games = List.of(
                game("20260520HHLG", KboTeam.HH, KboTeam.LG),
                game("20260520KIASSG", KboTeam.KIA, KboTeam.SSG));
        when(source.fetchSchedule(eq(TODAY.minusDays(WINDOW)), eq(TODAY.plusDays(WINDOW))))
                .thenReturn(new ScheduleBatch(games, Set.of()));
        when(ingestService.upsertAll(games, Set.of())).thenReturn(2);

        assertThat(svc.collectToday()).isEqualTo(2);
    }

    @Test
    void unreadableDoubleheaderGameDoesNotDeleteStoredSchedule() {
        // 1·2차전이 예정으로 저장된 뒤, 1차전 점수 칸을 읽지 못하고 2차전만 읽힌 부분 수집
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day" rowspan="2">06.05(금)</td>
                    <td class="play"><span>삼성</span><em><span class="win">?</span><span>vs</span><span class="lose">1</span></em><span>NC</span></td>
                  </tr>
                  <tr><td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td></tr>
                </tbody></table>
                """;
        GameRepository repository = mock(GameRepository.class);
        KboScheduleParser parser = new KboScheduleParser();
        ScheduleCollectorService svc = new ScheduleCollectorService(
                (from, to) -> parser.parse(html, from, to),
                new GameIngestService(repository), WINDOW, Clock.systemUTC());

        int upserted = svc.collect(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 10));

        assertThat(upserted).isEqualTo(1);
        verify(repository, never()).deleteByDateAndHomeTeamAndAwayTeamAndStatusAndGameIdNotIn(
                any(), any(), any(), any(), any());
    }
}
