package com.inplay.api.collector;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.inplay.collector.robots.RobotsViolationException;
import java.net.URI;
import org.junit.jupiter.api.Test;

class ScheduleCollectorSchedulerTest {

    private final ScheduleCollectorService service = mock(ScheduleCollectorService.class);
    private final ScheduleCollectorScheduler scheduler = new ScheduleCollectorScheduler(service);

    @Test
    void stopsCollectingAfterRobotsViolation() {
        when(service.collectToday())
                .thenThrow(new RobotsViolationException(URI.create("http://kbo.example/schedule"), "inplay"));

        scheduler.run();
        scheduler.run();

        verify(service, times(1)).collectToday();
    }

    @Test
    void retriesAfterOtherFailures() {
        when(service.collectToday()).thenThrow(new IllegalStateException("timeout")).thenReturn(1);

        scheduler.run();
        scheduler.run();

        verify(service, times(2)).collectToday();
    }
}
