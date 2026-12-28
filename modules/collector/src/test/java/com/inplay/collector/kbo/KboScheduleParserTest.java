package com.inplay.collector.kbo;

import static org.assertj.core.api.Assertions.assertThat;

import com.inplay.core.domain.game.Game;
import com.inplay.core.domain.game.GameStatus;
import com.inplay.core.domain.team.KboTeam;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 실제 KBO {@code #tblScheduleList} DOM 구조(2026-06 확인) 기반 fixture. */
class KboScheduleParserTest {

    private static final LocalDate FROM = LocalDate.of(2026, 5, 27);
    private static final LocalDate TO = LocalDate.of(2026, 6, 10);
    private final KboScheduleParser parser = new KboScheduleParser();

    @Test
    void parsesFinalGameWithWinLose() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day" rowspan="1">06.02(화)</td>
                    <td class="time"><b>18:30</b></td>
                    <td class="play"><span>한화</span><em><span class="lose">3</span><span>vs</span><span class="win">5</span></em><span>두산</span></td>
                    <td class="relay"><a href="?gameId=20260602HHOB0">리뷰</a></td>
                    <td>잠실</td><td>-</td>
                  </tr>
                </tbody></table>
                """;
        List<Game> games = parser.parse(html, FROM, TO).games();
        assertThat(games).hasSize(1);
        Game g = games.get(0);
        assertThat(g.id().value()).isEqualTo("20260602HHOB0");
        assertThat(g.date()).isEqualTo(LocalDate.of(2026, 6, 2));
        assertThat(g.awayTeam()).isEqualTo(KboTeam.HH);
        assertThat(g.homeTeam()).isEqualTo(KboTeam.DOOSAN);
        assertThat(g.status()).isEqualTo(GameStatus.FINAL);
        assertThat(g.score().home()).isEqualTo(5);
        assertThat(g.score().away()).isEqualTo(3);
    }

    @Test
    void carriesDateAcrossRowspan() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day" rowspan="2">06.02(화)</td>
                    <td class="play"><span>한화</span><em><span class="lose">3</span><span>vs</span><span class="win">5</span></em><span>두산</span></td>
                    <td class="relay"><a href="?gameId=20260602HHOB0">리뷰</a></td>
                  </tr>
                  <tr>
                    <td class="play"><span>NC</span><em><span class="lose">7</span><span>vs</span><span class="win">8</span></em><span>삼성</span></td>
                    <td class="relay"><a href="?gameId=20260602NCSS0">리뷰</a></td>
                  </tr>
                </tbody></table>
                """;
        List<Game> games = parser.parse(html, FROM, TO).games();
        assertThat(games).hasSize(2);
        // 2번째 행은 td.day 없음 → 직전 날짜 carry
        assertThat(games.get(1).date()).isEqualTo(LocalDate.of(2026, 6, 2));
        assertThat(games.get(1).awayTeam()).isEqualTo(KboTeam.NC);
        assertThat(games.get(1).homeTeam()).isEqualTo(KboTeam.SAMSUNG);
    }

    @Test
    void parsesDrawWithSameClass() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day">06.03(수)</td>
                    <td class="play"><span>한화</span><em><span class="same">3</span><span>vs</span><span class="same">3</span></em><span>두산</span></td>
                    <td class="relay"><a href="?gameId=20260603HHOB0">리뷰</a></td>
                  </tr>
                </tbody></table>
                """;
        List<Game> games = parser.parse(html, FROM, TO).games();
        assertThat(games).hasSize(1);
        assertThat(games.get(0).status()).isEqualTo(GameStatus.FINAL);
        assertThat(games.get(0).score().home()).isEqualTo(3);
        assertThat(games.get(0).score().away()).isEqualTo(3);
    }

    @Test
    void parsesScheduledGameSynthesizingGameId() {
        // 예정 경기: 점수 없이 vs만, td.relay 비어 href 없음 → 날짜+원정코드+홈코드+0 합성
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day">06.05(금)</td>
                    <td class="time"><b>18:30</b></td>
                    <td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td>
                    <td class="relay"></td>
                    <td>창원</td><td>-</td>
                  </tr>
                </tbody></table>
                """;
        List<Game> games = parser.parse(html, FROM, TO).games();
        assertThat(games).hasSize(1);
        Game g = games.get(0);
        assertThat(g.status()).isEqualTo(GameStatus.SCHEDULED);
        assertThat(g.score().home()).isZero();
        assertThat(g.score().away()).isZero();
        assertThat(g.awayTeam()).isEqualTo(KboTeam.SAMSUNG);
        assertThat(g.homeTeam()).isEqualTo(KboTeam.NC);
        assertThat(g.id().value()).isEqualTo("20260605SSNC0");
    }

    @Test
    void emptyOrNullHtmlReturnsEmpty() {
        assertThat(parser.parse("", FROM, TO).games()).isEmpty();
        assertThat(parser.parse(null, FROM, TO).games()).isEmpty();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void skipsRowWithUnknownTeam(CapturedOutput output) {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day">06.02(화)</td>
                    <td class="play"><span>한화</span><em><span class="win">5</span><span>vs</span><span class="lose">3</span></em><span>알수없음</span></td>
                    <td class="relay"><a href="?gameId=20260602HHXX0">리뷰</a></td>
                  </tr>
                </tbody></table>
                """;
        assertThat(parser.parse(html, FROM, TO).games()).isEmpty();
        assertThat(output).contains("1건").contains("한화 vs 알수없음");
    }

    @Test
    void resolvesYearByWeekdayAndDropsGamesOutsideRange() {
        // 비시즌(12월)에는 페이지가 다음 시즌 첫 달을 연다. 2027-03-20 은 토요일, 2026-03-20 은 금요일.
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day">03.20(토)</td>
                    <td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td>
                  </tr>
                </tbody></table>
                """;

        assertThat(parser.parse(html, LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 31)).games()).isEmpty();
        assertThat(parser.parse(html, LocalDate.of(2027, 3, 15), LocalDate.of(2027, 3, 25)).games())
                .extracting(Game::date).containsExactly(LocalDate.of(2027, 3, 20));
    }

    @Test
    void unresolvableDateIsNotReplacedByPreviousDate() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day">06.05(금)</td>
                    <td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td>
                  </tr>
                  <tr>
                    <td class="day">미정</td>
                    <td class="play"><span>한화</span><em><span>vs</span></em><span>LG</span></td>
                  </tr>
                </tbody></table>
                """;

        assertThat(parser.parse(html, FROM, TO).games()).extracting(Game::homeTeam).containsExactly(KboTeam.NC);
    }

    @Test
    void doubleheaderGetsDistinctSynthesizedIds() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day" rowspan="3">06.05(금)</td>
                    <td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td>
                  </tr>
                  <tr><td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td></tr>
                  <tr><td class="play"><span>한화</span><em><span>vs</span></em><span>LG</span></td></tr>
                </tbody></table>
                """;

        assertThat(parser.parse(html, FROM, TO).games()).extracting(g -> g.id().value())
                .containsExactly("20260605SSNC1", "20260605SSNC2", "20260605HHLG0");
    }

    @Test
    void secondDoubleheaderGameKeepsNumberAfterFirstIsFinal() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day" rowspan="2">06.05(금)</td>
                    <td class="play"><span>삼성</span><em><span class="win">3</span><span>vs</span><span class="lose">1</span></em><span>NC</span></td>
                    <td class="relay"><a href="?gameId=20260605SSNC1">리뷰</a></td>
                  </tr>
                  <tr><td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td></tr>
                </tbody></table>
                """;

        assertThat(parser.parse(html, FROM, TO).games()).extracting(g -> g.id().value())
                .containsExactly("20260605SSNC1", "20260605SSNC2");
    }

    @Test
    void canceledGameIsMarkedCanceled() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day">06.05(금)</td>
                    <td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td>
                    <td class="relay"></td>
                    <td>창원</td><td>우천취소</td>
                  </tr>
                </tbody></table>
                """;

        assertThat(parser.parse(html, FROM, TO).games()).extracting(Game::status)
                .containsExactly(GameStatus.CANCELED);
    }

    @Test
    void rowWithUnreadableScoreIsSkipped() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day" rowspan="2">06.05(금)</td>
                    <td class="play"><span>삼성</span><em><span class="win">?</span><span>vs</span><span class="lose">1</span></em><span>NC</span></td>
                  </tr>
                  <tr><td class="play"><span>한화</span><em><span>vs</span></em><span>LG</span></td></tr>
                </tbody></table>
                """;

        assertThat(parser.parse(html, FROM, TO).games()).extracting(Game::homeTeam).containsExactly(KboTeam.LG);
    }

    @Test
    void missingMatchupProtectsExistingDoubleheaderAndKeepsExplicitId() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr><td class="day" rowspan="2">06.05(금)</td><td class="time">14:00</td></tr>
                  <tr><td class="play"><span>삼성</span><em>vs</em><span>NC</span></td>
                      <td class="relay"><a href="?gameId=20260605SSNC2">중계</a></td></tr>
                </tbody></table>
                """;

        ScheduleBatch batch = parser.parse(html, FROM, TO);
        assertThat(batch.incompleteDates()).containsExactly(LocalDate.of(2026, 6, 5));
        assertThat(batch.games()).extracting(g -> g.id().value()).containsExactly("20260605SSNC2");

        ScheduleBatch noLink = parser.parse(html.replace("gameId=", "other="), FROM, TO);
        assertThat(noLink.incompleteDates()).containsExactly(LocalDate.of(2026, 6, 5));
        assertThat(noLink.games()).isEmpty();
    }

    @Test
    void missingTeamDoesNotTurnSecondGameIntoSingleGame() {
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr><td class="day" rowspan="3">06.05(금)</td><td class="play"><span>삼성</span></td></tr>
                  <tr><td class="play"><span>삼성</span><em>vs</em><span>NC</span></td></tr>
                  <tr><td class="play"><span>KT</span><em>vs</em><span>LG</span></td></tr>
                  <tr><td class="day">06.06(토)</td>
                      <td class="play"><span>삼성</span><em>vs</em><span>NC</span></td></tr>
                </tbody></table>
                """;

        ScheduleBatch batch = parser.parse(html, FROM, TO);
        assertThat(batch.incompleteDates()).containsExactly(LocalDate.of(2026, 6, 5));
        assertThat(batch.games()).extracting(g -> g.id().value())
                .containsExactly("20260605KTLG0", "20260606SSNC0");
    }

    @Test
    void datesWithDroppedRowsAreReportedIncomplete() {
        // 06.05 더블헤더 1차전 점수 불명, 06.06 모르는 팀, 06.07 팀 칸 부족. 06.09 는 전부 읽힌 날
        String html = """
                <table id="tblScheduleList"><tbody>
                  <tr>
                    <td class="day" rowspan="2">06.05(금)</td>
                    <td class="play"><span>삼성</span><em><span class="win">?</span><span>vs</span><span class="lose">1</span></em><span>NC</span></td>
                  </tr>
                  <tr><td class="play"><span>삼성</span><em><span>vs</span></em><span>NC</span></td></tr>
                  <tr>
                    <td class="day">06.06(토)</td>
                    <td class="play"><span>한화</span><em><span>vs</span></em><span>알수없음</span></td>
                  </tr>
                  <tr>
                    <td class="day">06.07(일)</td>
                    <td class="play"><span>한화</span></td>
                  </tr>
                  <tr>
                    <td class="day">06.09(화)</td>
                    <td class="play"><span>한화</span><em><span>vs</span></em><span>LG</span></td>
                  </tr>
                </tbody></table>
                """;

        ScheduleBatch batch = parser.parse(html, FROM, TO);

        assertThat(batch.games()).extracting(g -> g.id().value())
                .containsExactly("20260605SSNC2", "20260609HHLG0");
        assertThat(batch.incompleteDates()).containsExactlyInAnyOrder(
                LocalDate.of(2026, 6, 5), LocalDate.of(2026, 6, 6), LocalDate.of(2026, 6, 7));
    }
}
