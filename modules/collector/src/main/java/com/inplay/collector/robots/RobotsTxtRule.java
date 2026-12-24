package com.inplay.collector.robots;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** robots.txt 규칙. 그룹 병합·와일드카드·우선순위는 RFC 9309 2.2 절을 따른다. */
public record RobotsTxtRule(List<Group> groups) {

    public RobotsTxtRule {
        Objects.requireNonNull(groups, "groups required");
        groups = List.copyOf(groups);
    }

    public static RobotsTxtRule allowAll() {
        return new RobotsTxtRule(List.of());
    }

    /** @param path 경로와 쿼리 문자열 (예: {@code /a?b=1}) */
    public boolean allowed(String path, String userAgent) {
        Objects.requireNonNull(path, "path required");
        Objects.requireNonNull(userAgent, "userAgent required");
        boolean allowed = true;
        int longest = -1;
        for (Rule rule : rulesFor(userAgent)) {
            int length = rule.path().length();
            if (rule.matches(path) && (length > longest || (length == longest && rule.allow()))) {
                longest = length;
                allowed = rule.allow();
            }
        }
        return allowed;
    }

    /** 이름이 맞는 그룹이 있으면 그 그룹들만, 없으면 {@code *} 그룹들을 합쳐 쓴다. */
    private List<Rule> rulesFor(String userAgent) {
        String uaLower = userAgent.toLowerCase();
        List<Group> named = groups.stream()
                .filter(g -> g.userAgents().stream()
                        .anyMatch(ua -> !ua.equals("*") && uaLower.contains(ua.toLowerCase())))
                .toList();
        List<Group> matched = named.isEmpty()
                ? groups.stream().filter(g -> g.userAgents().contains("*")).toList()
                : named;
        return matched.stream().flatMap(g -> g.rules().stream()).toList();
    }

    public static RobotsTxtRule parse(String body) {
        Objects.requireNonNull(body, "body required");
        List<Group> groups = new ArrayList<>();
        List<String> uas = new ArrayList<>();
        List<Rule> rules = new ArrayList<>();
        boolean inRules = false;

        for (String rawLine : body.split("\\R")) {
            String line = stripComment(rawLine).trim();
            int colon = line.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String field = line.substring(0, colon).trim().toLowerCase();
            String value = line.substring(colon + 1).trim();
            switch (field) {
                case "user-agent" -> {
                    if (inRules) {
                        groups.add(new Group(uas, rules));
                        uas.clear();
                        rules.clear();
                        inRules = false;
                    }
                    if (!value.isEmpty()) {
                        uas.add(value);
                    }
                }
                case "allow", "disallow" -> {
                    if (!value.isEmpty()) {
                        rules.add(new Rule(value, field.equals("allow")));
                    }
                    inRules = true;
                }
                default -> { /* sitemap, crawl-delay 등 무시 */ }
            }
        }
        groups.add(new Group(uas, rules));
        return new RobotsTxtRule(groups);
    }

    private static String stripComment(String line) {
        int hash = line.indexOf('#');
        return hash < 0 ? line : line.substring(0, hash);
    }

    public record Group(List<String> userAgents, List<Rule> rules) {
        public Group {
            userAgents = List.copyOf(userAgents);
            rules = List.copyOf(rules);
        }
    }

    public record Rule(String path, boolean allow) {
        public Rule {
            Objects.requireNonNull(path, "path required");
        }

        boolean matches(String target) {
            boolean anchored = path.endsWith("$");
            String body = anchored ? path.substring(0, path.length() - 1) : path;
            String regex = Arrays.stream(body.split("\\*", -1))
                    .map(Pattern::quote)
                    .collect(Collectors.joining(".*"));
            return Pattern.compile(anchored ? regex + "$" : regex).matcher(target).lookingAt();
        }
    }
}
