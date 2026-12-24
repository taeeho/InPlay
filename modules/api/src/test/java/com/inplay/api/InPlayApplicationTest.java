package com.inplay.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.inplay.api.collector.ScheduleCollectorScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * application.yml 기본값으로 컨텍스트가 뜨는지 확인. 외부로 나가는 스케줄러는 끄고 주소는 닫힌 로컬 포트로 돌린다.
 * 수집 스케줄러는 켜 둬야 주기 값 파싱까지 검증된다.
 */
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=mongodb://localhost:1/inplay",
        "inplay.collector.kbo.mode=http",
        "inplay.collector.kbo.schedule-url=http://localhost:1/schedule",
        "inplay.collector.schedule.enabled=true",
        "inplay.brief.scheduler.enabled=false",
        "inplay.journal.scheduler.enabled=false"
})
class InPlayApplicationTest {

    @Autowired ApplicationContext context;

    @Test
    void contextStartsWithDefaultConfiguration() {
        assertThat(context.getBean(ScheduleCollectorScheduler.class)).isNotNull();
    }
}
