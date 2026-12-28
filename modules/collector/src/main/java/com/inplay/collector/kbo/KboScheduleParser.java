package com.inplay.collector.kbo;

import com.inplay.core.domain.game.Game;
import com.inplay.core.domain.game.GameStatus;
import com.inplay.core.domain.game.Score;
import com.inplay.core.domain.id.GameId;
import com.inplay.core.domain.team.KboTeam;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * KBO {@code /Schedule/Schedule.aspx} 의 SSR된 {@code #tblScheduleList} DOM 파싱.
 *
 * <p>실제 DOM 구조(2026-06 확인):
 * <ul>
 *   <li>row: {@code #tblScheduleList tbody tr}
 *   <li>날짜: {@code td.day} "MM.DD(요일)" — 같은 날 첫 경기에만 rowspan, 이후 행은 직전 날짜 carry.
 *       연도 표기가 없고 비시즌에는 다음 시즌 달이 열리므로, 요청 구간 근처에서 요일이 맞는 연도를 고른다.
 *   <li>경기: {@code td.play} = {@code <span>원정</span><em>점수</em><span>홈</span>} (구장으로 검증: 오른쪽=홈)
 *   <li>점수: {@code em > span.win/.lose/.same} 숫자 2개 → FINAL, 점수 없이 vs만 → SCHEDULED
 *   <li>gameId: {@code td.relay a[href]} 의 gameId 파라미터(FINAL). 예정 경기는 href가 없어
 *       날짜+원정코드+홈코드+순번으로 합성. 순번은 KBO 규칙대로 단일 경기 0, 더블헤더 1·2.
 * </ul>
 *
 * <p>외부 한글 팀명을 내부 코드 키로 번역하는 경계 계층(anti-corruption layer) — 한글 팀명 매핑은
 * 여기서만 둔다(CLAUDE.md "팀명 한글 하드코딩 X"는 도메인/비즈니스 로직 대상, 외부 DOM 번역 경계는 예외).
 *
 * <p>한계: 페이지가 여는 한 달만 읽는다. 구간이 여러 달에 걸치면 다른 달 경기는 빠진다.
 *
 * <p>FINAL·SCHEDULED·CANCELED(마지막 칸 비고의 "취소")만 구분한다. LIVE·POSTPONED 표기는 확인하지 못했다.
 */
public final class KboScheduleParser {

    private record TeamRef(String gameIdCode, KboTeam team) {}

    private record MissingMatchup(LocalDate date, TeamRef knownTeam) {
        boolean couldMatch(ParsedRow row) {
            return date.equals(row.date())
                    && (knownTeam == null || knownTeam.equals(row.home()) || knownTeam.equals(row.away()));
        }
    }

    /** score 가 null 이면 점수를 읽지 못한 행. 더블헤더 순번 계산에는 필요해 남겨 둔다. */
    private record ParsedRow(
            LocalDate date, TeamRef home, TeamRef away, GameStatus status, Score score, String kboGameId) {

        String idPrefix() {
            return DateTimeFormatter.BASIC_ISO_DATE.format(date) + away.gameIdCode() + home.gameIdCode();
        }
    }

    private static final Map<String, TeamRef> TEAMS = Map.ofEntries(
            Map.entry("한화", new TeamRef("HH", KboTeam.HH)),
            Map.entry("두산", new TeamRef("OB", KboTeam.DOOSAN)),
            Map.entry("LG", new TeamRef("LG", KboTeam.LG)),
            Map.entry("KIA", new TeamRef("HT", KboTeam.KIA)),
            Map.entry("SSG", new TeamRef("SK", KboTeam.SSG)),
            Map.entry("KT", new TeamRef("KT", KboTeam.KT)),
            Map.entry("키움", new TeamRef("WO", KboTeam.KIWOOM)),
            Map.entry("NC", new TeamRef("NC", KboTeam.NC)),
            Map.entry("삼성", new TeamRef("SS", KboTeam.SAMSUNG)),
            Map.entry("롯데", new TeamRef("LT", KboTeam.LOTTE)));

    private static final Logger log = LoggerFactory.getLogger(KboScheduleParser.class);

    private static final Pattern DAY = Pattern.compile("(\\d{1,2})\\.(\\d{1,2})\\(([월화수목금토일])\\)");
    private static final String WEEKDAYS = "월화수목금토일";
    private static final Pattern SCORE = Pattern.compile("\\d{1,2}");
    private static final Pattern GAME_ID = Pattern.compile("gameId=([0-9A-Za-z]+)");

    /** @return {@code [from, to]} 안의 경기만. */
    public ScheduleBatch parse(String html, LocalDate from, LocalDate to) {
        if (html == null || html.isBlank()) {
            return ScheduleBatch.empty();
        }
        Document doc = Jsoup.parse(html);
        List<ParsedRow> rows = new ArrayList<>();
        List<String> unknownMatchups = new ArrayList<>();
        List<MissingMatchup> missing = new ArrayList<>();
        Set<LocalDate> incompleteDates = new HashSet<>();
        LocalDate carriedDate = null;
        for (Element row : doc.select("#tblScheduleList tbody tr")) {
            Element dayCell = row.selectFirst("td.day");
            if (dayCell != null) {
                carriedDate = resolveDate(dayCell.text(), from.getYear() - 1, to.getYear() + 1);
                if (carriedDate == null) {
                    log.warn("KBO 일정 날짜를 해석하지 못해 건너뜀: '{}'", dayCell.text());
                }
            }
            if (carriedDate == null || carriedDate.isBefore(from) || carriedDate.isAfter(to)) {
                continue;
            }
            Element play = row.selectFirst("td.play");
            List<String> teamNames = play == null ? List.of() : play.children().stream()
                    .filter(e -> e.tagName().equals("span"))
                    .map(e -> e.text().trim())
                    .toList();
            TeamRef away = teamNames.isEmpty() ? null : TEAMS.get(teamNames.get(0));
            TeamRef home = teamNames.size() < 2 ? null : TEAMS.get(teamNames.get(1));
            if (away == null || home == null) {
                if (teamNames.size() >= 2) {
                    unknownMatchups.add(teamNames.get(0) + " vs " + teamNames.get(1));
                }
                missing.add(new MissingMatchup(carriedDate, away != null ? away : home));
                incompleteDates.add(carriedDate);
                continue;
            }
            rows.add(parseRow(row, play, carriedDate, away, home));
        }
        if (!unknownMatchups.isEmpty()) {
            log.warn("모르는 팀명이라 버린 일정 {}건: {}", unknownMatchups.size(), unknownMatchups);
        }
        List<Game> games = toGames(rows, incompleteDates, missing);
        return new ScheduleBatch(games, incompleteDates);
    }

    private static LocalDate resolveDate(String text, int firstYear, int lastYear) {
        Matcher m = DAY.matcher(text);
        if (!m.find()) {
            return null;
        }
        MonthDay day = MonthDay.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        DayOfWeek weekday = DayOfWeek.of(WEEKDAYS.indexOf(m.group(3)) + 1);
        for (int year = firstYear; year <= lastYear; year++) {
            if (day.isValidYear(year) && day.atYear(year).getDayOfWeek() == weekday) {
                return day.atYear(year);
            }
        }
        return null;
    }

    /** 더블헤더는 같은 대진이 2행이라, 전체 행을 모은 뒤에야 합성 순번을 정할 수 있다. */
    private static List<Game> toGames(
            List<ParsedRow> rows, Set<LocalDate> incompleteDates, List<MissingMatchup> missing) {
        Map<String, Integer> total = new HashMap<>();
        for (ParsedRow row : rows) {
            total.merge(row.idPrefix(), 1, Integer::sum);
        }
        Map<String, Integer> seen = new HashMap<>();
        List<Game> games = new ArrayList<>();
        for (ParsedRow row : rows) {
            int nth = seen.merge(row.idPrefix(), 1, Integer::sum);
            // 누락된 행이 같은 대진일 수 있으면 단일 경기 ID를 추측하지 않는다.
            if (row.kboGameId() == null && total.get(row.idPrefix()) == 1
                    && missing.stream().anyMatch(m -> m.couldMatch(row))) {
                continue;
            }
            String gameId = row.kboGameId() != null
                    ? row.kboGameId()
                    : row.idPrefix() + (total.get(row.idPrefix()) > 1 ? nth : 0);
            if (row.score() == null) {
                log.warn("점수를 읽지 못해 버린 경기: {}", gameId);
                incompleteDates.add(row.date());
                continue;
            }
            games.add(new Game(new GameId(gameId), row.date(),
                    row.home().team(), row.away().team(), row.status(), row.score()));
        }
        return List.copyOf(games);
    }

    private static ParsedRow parseRow(
            Element row, Element play, LocalDate date, TeamRef away, TeamRef home) {
        List<Element> scoreSpans =
                play.select("em > span.win, em > span.lose, em > span.same");
        GameStatus status;
        Score score;
        if (row.select("td").last().text().contains("취소")) {
            score = Score.zero();
            status = GameStatus.CANCELED;
        } else if (scoreSpans.size() >= 2) {
            score = parseScore(scoreSpans.get(0).text().trim(), scoreSpans.get(1).text().trim());
            status = GameStatus.FINAL;
        } else {
            score = Score.zero();
            status = GameStatus.SCHEDULED;
        }

        return new ParsedRow(date, home, away, status, score, extractGameId(row));
    }

    private static String extractGameId(Element row) {
        Element link = row.selectFirst("td.relay a[href]");
        if (link == null) {
            return null;
        }
        Matcher m = GAME_ID.matcher(link.attr("href"));
        return m.find() ? m.group(1) : null;
    }

    private static Score parseScore(String away, String home) {
        if (!SCORE.matcher(away).matches() || !SCORE.matcher(home).matches()) {
            return null;
        }
        return new Score(Integer.parseInt(home), Integer.parseInt(away));
    }
}
