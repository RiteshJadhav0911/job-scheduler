package com.scheduler.service;

import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CronServiceTest {

    private final CronService cronService = new CronService();

    @Test
    void everyMinuteFiresNextMinute() {
        ZonedDateTime after = ZonedDateTime.of(2026, 1, 1, 10, 30, 15, 0, ZoneOffset.UTC);
        ZonedDateTime next = cronService.nextFireTime("* * * * *", "UTC", after);
        assertEquals(ZonedDateTime.of(2026, 1, 1, 10, 31, 0, 0, ZoneOffset.UTC), next);
    }

    @Test
    void dailyMidnightSkipsToNextDayWhenAlreadyPast() {
        ZonedDateTime after = ZonedDateTime.of(2026, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC);
        ZonedDateTime next = cronService.nextFireTime("0 0 * * *", "UTC", after);
        assertEquals(ZonedDateTime.of(2026, 1, 2, 0, 0, 0, 0, ZoneOffset.UTC), next);
    }

    @Test
    void everyFifteenMinutesHonorsStep() {
        ZonedDateTime after = ZonedDateTime.of(2026, 1, 1, 10, 16, 0, 0, ZoneOffset.UTC);
        ZonedDateTime next = cronService.nextFireTime("*/15 * * * *", "UTC", after);
        assertEquals(ZonedDateTime.of(2026, 1, 1, 10, 30, 0, 0, ZoneOffset.UTC), next);
    }

    @Test
    void weekdayMondayNineAm() {
        // 2026-01-01 is a Thursday
        ZonedDateTime after = ZonedDateTime.of(2026, 1, 1, 8, 0, 0, 0, ZoneOffset.UTC);
        ZonedDateTime next = cronService.nextFireTime("0 9 * * 1", "UTC", after);
        assertEquals(ZonedDateTime.of(2026, 1, 5, 9, 0, 0, 0, ZoneOffset.UTC), next); // next Monday
    }
}
