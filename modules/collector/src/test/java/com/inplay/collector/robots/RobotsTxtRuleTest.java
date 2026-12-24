package com.inplay.collector.robots;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RobotsTxtRuleTest {

    @Test
    void allowAllWhenNoGroups() {
        RobotsTxtRule rule = RobotsTxtRule.parse("");
        assertThat(rule.allowed("/anything", "inplay/0.1")).isTrue();
    }

    @Test
    void wildcardDisallowBlocksMatchingPrefix() {
        String body = """
                User-agent: *
                Disallow: /private
                """;
        RobotsTxtRule rule = RobotsTxtRule.parse(body);
        assertThat(rule.allowed("/private/data", "inplay/0.1")).isFalse();
        assertThat(rule.allowed("/public", "inplay/0.1")).isTrue();
    }

    @Test
    void specificUserAgentOverridesWildcard() {
        String body = """
                User-agent: *
                Disallow: /

                User-agent: inplay
                Disallow: /private
                """;
        RobotsTxtRule rule = RobotsTxtRule.parse(body);
        assertThat(rule.allowed("/schedule", "inplay/0.1")).isTrue();
        assertThat(rule.allowed("/private/a", "inplay/0.1")).isFalse();
        assertThat(rule.allowed("/schedule", "OtherBot/1.0")).isFalse();
    }

    @Test
    void commentsAndBlankLinesIgnored() {
        String body = """
                # comment
                User-agent: *
                # block private
                Disallow: /private

                """;
        RobotsTxtRule rule = RobotsTxtRule.parse(body);
        assertThat(rule.allowed("/private", "inplay/0.1")).isFalse();
        assertThat(rule.allowed("/", "inplay/0.1")).isTrue();
    }

    @Test
    void emptyDisallowMeansAllowAll() {
        String body = """
                User-agent: *
                Disallow:
                """;
        RobotsTxtRule rule = RobotsTxtRule.parse(body);
        assertThat(rule.allowed("/anything", "inplay/0.1")).isTrue();
    }

    @Test
    void allowAllStaticConstructor() {
        assertThat(RobotsTxtRule.allowAll().allowed("/", "x")).isTrue();
    }

    @Test
    void blankLineInsideGroupDoesNotEndIt() {
        assertThat(allowed("User-agent: *\n\nDisallow: /private\n", "/private/a")).isFalse();
    }

    @Test
    void wildcardAndEndAnchor() {
        String body = "User-agent: *\nDisallow: /*.asmx\nDisallow: /end$\n";
        assertThat(allowed(body, "/ws/Schedule.asmx/GetScheduleList")).isFalse();
        assertThat(allowed(body, "/end")).isFalse();
        assertThat(allowed(body, "/end/more")).isTrue();
        assertThat(allowed(body, "/ws/Schedule.aspx")).isTrue();
    }

    @Test
    void repeatedGroupsForSameUserAgentAreMerged() {
        String wildcard = "User-agent: *\nDisallow: /a\n\nUser-agent: *\nDisallow: /b\n";
        assertThat(allowed(wildcard, "/a")).isFalse();
        assertThat(allowed(wildcard, "/b")).isFalse();

        String specific = "User-agent: inplay\nDisallow: /a\n\nUser-agent: inplay\nDisallow: /b\n";
        assertThat(allowed(specific, "/a")).isFalse();
        assertThat(allowed(specific, "/b")).isFalse();
    }

    @Test
    void longestRuleWinsAndAllowWinsTie() {
        String body = "User-agent: *\nDisallow: /\nAllow: /Schedule/\nDisallow: /Schedule/private\n";
        assertThat(allowed(body, "/Schedule/Schedule.aspx")).isTrue();
        assertThat(allowed(body, "/Schedule/private/x")).isFalse();
        assertThat(allowed(body, "/other")).isFalse();
        assertThat(allowed("User-agent: *\nDisallow: /a\nAllow: /a\n", "/a")).isTrue();
    }

    @Test
    void siteWideBlockAfterNoticeComment() {
        // 2026-12-15 이후 KBO robots.txt 형태
        String body = "# 자동 수집 금지 안내문\n\nUser-agent: *\nDisallow: /\n";
        assertThat(allowed(body, "/Schedule/Schedule.aspx")).isFalse();
    }

    private static boolean allowed(String body, String path) {
        return RobotsTxtRule.parse(body).allowed(path, "inplay/0.1");
    }
}
