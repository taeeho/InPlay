package com.inplay.collector.kbo;

import java.time.LocalDate;

public interface ScheduleSource {
    ScheduleBatch fetchSchedule(LocalDate from, LocalDate to);
}
