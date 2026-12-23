package podium;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

enum Period {
    DAY, WEEK, MONTH, EVER;

    /** First day of the period a date belongs to. Weeks start on Monday. */
    LocalDate start(LocalDate day) {
        return switch (this) {
            case DAY -> day;
            case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> day.withDayOfMonth(1);
            case EVER -> LocalDate.EPOCH;
        };
    }

    /** Time left before the board starts again. Meaningless for EVER. */
    Duration left(ZonedDateTime now) {
        LocalDate start = start(now.toLocalDate());
        LocalDate next = switch (this) {
            case DAY -> start.plusDays(1);
            case WEEK -> start.plusWeeks(1);
            case MONTH -> start.plusMonths(1);
            case EVER -> LocalDate.of(9999, 1, 1);
        };
        return Duration.between(now, next.atStartOfDay(now.getZone()));
    }
}
