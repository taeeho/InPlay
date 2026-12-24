package com.inplay.api.collector;

import com.inplay.collector.robots.RobotsViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 주기적으로 KBO 일정을 수집해 mongo 에 적재. 기본 5분 간격(부팅 후 10초 뒤 첫 tick).
 * KBO robots.txt 차단으로 기본은 꺼져 있고(ADR-015) inplay.collector.schedule.enabled=true 일 때만 돈다.
 */
@Component
@ConditionalOnProperty(prefix = "inplay.collector.schedule", name = "enabled", havingValue = "true")
public class ScheduleCollectorScheduler {

    private static final Logger log = LoggerFactory.getLogger(ScheduleCollectorScheduler.class);

    private final ScheduleCollectorService service;
    private volatile boolean blockedByRobots;

    public ScheduleCollectorScheduler(ScheduleCollectorService service) {
        this.service = service;
    }

    // fixedDelayString/initialDelayString 은 ISO-8601(PT…) 또는 millis 만 허용 — "5m" 같은 simple 표기 불가.
    @Scheduled(
            fixedDelayString = "${inplay.collector.schedule.interval:PT5M}",
            initialDelayString = "${inplay.collector.schedule.initial-delay:PT10S}")
    public void run() {
        if (blockedByRobots) {
            return;
        }
        try {
            int upserted = service.collectToday();
            log.info("schedule collect tick upserted={}", upserted);
        } catch (RobotsViolationException e) {
            blockedByRobots = true;
            log.warn("robots.txt 차단으로 수집 중단 (재시작 전까지 재시도 안 함) url={}", e.url());
        } catch (RuntimeException e) {
            log.error("schedule collect tick failed", e);
        }
    }
}
