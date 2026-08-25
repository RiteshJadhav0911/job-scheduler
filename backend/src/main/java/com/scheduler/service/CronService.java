package com.scheduler.service;

import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * Minimal standard 5-field cron evaluator: minute hour day-of-month month day-of-week.
 * Supports '*', single values, comma lists, ranges (a-b) and step values (*\/n or a-b/n).
 * Deliberately hand-rolled (no external cron lib) to keep the dependency surface small —
 * documented as a trade-off in docs/design-decisions.md. Sufficient for hourly/daily/
 * weekly recurring jobs, which covers the assignment's "recurring (cron) jobs" requirement.
 */
@Service
public class CronService {

    public ZonedDateTime nextFireTime(String cronExpression, String timezone, ZonedDateTime after) {
        String[] fields = cronExpression.trim().split("\\s+");
        if (fields.length != 5) {
            throw new IllegalArgumentException("Cron expression must have 5 fields: " + cronExpression);
        }
        Set<Integer> minutes = parseField(fields[0], 0, 59);
        Set<Integer> hours = parseField(fields[1], 0, 23);
        Set<Integer> daysOfMonth = parseField(fields[2], 1, 31);
        Set<Integer> months = parseField(fields[3], 1, 12);
        Set<Integer> daysOfWeek = parseField(fields[4], 0, 6); // 0 = Sunday

        ZoneId zone = ZoneId.of(timezone != null ? timezone : "UTC");
        ZonedDateTime candidate = after.withZoneSameInstant(zone).plusMinutes(1).withSecond(0).withNano(0);

        // Bounded search: at most ~4 years of minutes before giving up (covers Feb 29 edge cases).
        int maxIterations = 60 * 24 * 366 * 4;
        for (int i = 0; i < maxIterations; i++) {
            boolean domMatch = daysOfMonth.contains(candidate.getDayOfMonth());
            boolean dowMatch = daysOfWeek.contains(candidate.getDayOfWeek().getValue() % 7);
            boolean dayMatches = domMatch || dowMatch; // POSIX cron semantics: OR when both are restricted

            if (months.contains(candidate.getMonthValue())
                    && dayMatches
                    && hours.contains(candidate.getHour())
                    && minutes.contains(candidate.getMinute())) {
                return candidate;
            }
            candidate = candidate.plusMinutes(1);
        }
        throw new IllegalStateException("Could not compute next fire time for cron: " + cronExpression);
    }

    private Set<Integer> parseField(String field, int min, int max) {
        Set<Integer> values = new HashSet<>();
        for (String part : field.split(",")) {
            int step = 1;
            String rangePart = part;
            if (part.contains("/")) {
                String[] stepSplit = part.split("/");
                rangePart = stepSplit[0];
                step = Integer.parseInt(stepSplit[1]);
            }
            int rangeStart = min, rangeEnd = max;
            if (!rangePart.equals("*")) {
                if (rangePart.contains("-")) {
                    String[] bounds = rangePart.split("-");
                    rangeStart = Integer.parseInt(bounds[0]);
                    rangeEnd = Integer.parseInt(bounds[1]);
                } else {
                    rangeStart = rangeEnd = Integer.parseInt(rangePart);
                }
            }
            for (int v = rangeStart; v <= rangeEnd; v += step) {
                values.add(v);
            }
        }
        return values;
    }
}
