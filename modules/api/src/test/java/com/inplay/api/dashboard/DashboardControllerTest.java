package com.inplay.api.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.inplay.api.brief.DefaultUserProperties;
import com.inplay.core.domain.team.KboTeam;
import com.inplay.decision.brief.BriefGenerator;
import com.inplay.decision.brief.WinProbabilityBrief;
import com.inplay.ingest.game.GameDocument;
import com.inplay.ingest.game.GameRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.regex.Pattern;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = DashboardController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(DashboardControllerTest.TestConfig.class)
class DashboardControllerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);

    @Autowired MockMvc mvc;
    @MockBean GameRepository repository;
    @MockBean BriefGenerator briefGenerator;

    static class TestConfig {
        @Bean DefaultUserProperties user() {
            return new DefaultUserProperties("taeeho", KboTeam.HH, "Asia/Seoul", null, null, null);
        }
        @Bean Clock clock() {
            return Clock.fixed(TODAY.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant(), ZoneId.of("Asia/Seoul"));
        }
    }

    @Test
    void indexReturns200AndShowsUser() throws Exception {
        when(repository.findByDateBetween(any(), any())).thenReturn(List.of());

        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("user", "today", "rows", "recent"))
                .andExpect(content().string(Matchers.containsString("taeeho")))
                .andExpect(content().string(Matchers.containsString("KBO 동반시청")))
                .andExpect(content().string(Matchers.containsString("저장된 오늘 경기가 없습니다")))
                .andExpect(content().string(Matchers.containsString("경기 일정 수집이 꺼져 있어")));
    }

    @Test
    void pageAssetsAreServedLocally() throws Exception {
        when(repository.findByDateBetween(any(), any())).thenReturn(List.of());
        String html = mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        for (String errorPage : List.of("404", "5xx")) {
            html += new ClassPathResource("templates/error/" + errorPage + ".html")
                    .getContentAsString(StandardCharsets.UTF_8);
        }

        List<String> assets = Pattern.compile("<(?:link|script)[^>]*(?:href|src)=\"([^\"]+)\"").matcher(html)
                .results().map(m -> m.group(1)).toList();

        assertThat(assets).hasSizeGreaterThanOrEqualTo(3).allMatch(a -> a.startsWith("/"));
        for (String asset : assets) {
            mvc.perform(get(asset)).andExpect(status().isOk());
        }
    }

    @Test
    void recentGamesAreNewestFirstWithKoreanLabels() throws Exception {
        when(repository.findByDateBetween(any(), any())).thenReturn(List.of());
        when(repository.findByDateBetween(TODAY.minusDays(7), TODAY.minusDays(1))).thenReturn(List.of(
                GameDocument.forNew("old", TODAY.minusDays(5), "DOOSAN", "HH", "FINAL",
                        new GameDocument.ScoreDocument(5, 3)),
                GameDocument.forNew("new", TODAY.minusDays(1), "KT", "LG", "CANCELED",
                        new GameDocument.ScoreDocument(0, 0))));

        mvc.perform(get("/"))
                .andExpect(content().string(Matchers.stringContainsInOrder(
                        "5/19 (화)", "LG", "KT", "취소", "5/15 (금)", "한화", "3 : 5", "두산", "종료")));
    }

    @Test
    void missingPredictionIsShownAsNotReady() throws Exception {
        when(repository.findByDateBetween(any(), any())).thenReturn(List.of());
        when(repository.findByDateBetween(TODAY, TODAY)).thenReturn(List.of(GameDocument.forNew(
                "g", TODAY, "HH", "LG", "SCHEDULED", new GameDocument.ScoreDocument(0, 0))));
        when(briefGenerator.generate(any(), any(), any())).thenReturn(new WinProbabilityBrief(
                new com.inplay.core.domain.id.GameId("g"), TODAY, KboTeam.HH, KboTeam.LG,
                null, KboTeam.HH, "모델 미준비 (ONNX 산출물 없음)"));

        mvc.perform(get("/dashboard/today"))
                .andExpect(content().string(Matchers.containsString("승률 예측 준비 전")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("ONNX"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("**"))));
    }

    @Test
    void todayFragmentReturnsPartialMarkup() throws Exception {
        when(repository.findByDateBetween(any(), any())).thenReturn(List.of());

        mvc.perform(get("/dashboard/today"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("today-block")))
                .andExpect(content().string(Matchers.containsString("새로고침")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("<!doctype html>"))));
    }

    @Test
    void indexRendersTodayGames() throws Exception {
        var todayGame = GameDocument.forNew(
                "20260520HHLG", TODAY, "HH", "LG", "SCHEDULED",
                new GameDocument.ScoreDocument(0, 0));
        when(repository.findByDateBetween(TODAY, TODAY)).thenReturn(List.of(todayGame));
        when(repository.findByDateBetween(LocalDate.of(2026, 3, 1), TODAY.minusDays(1))).thenReturn(List.of());
        when(repository.findByDateBetween(TODAY.minusDays(7), TODAY.minusDays(1))).thenReturn(List.of());
        when(briefGenerator.generate(any(), any(), any()))
                .thenReturn(new WinProbabilityBrief(
                        new com.inplay.core.domain.id.GameId("20260520HHLG"),
                        TODAY, KboTeam.HH, KboTeam.LG,
                        0.62, KboTeam.HH, null));

        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("한화")))
                .andExpect(content().string(Matchers.containsString("LG")))
                .andExpect(content().string(Matchers.containsString("62.0%")));
    }
}
