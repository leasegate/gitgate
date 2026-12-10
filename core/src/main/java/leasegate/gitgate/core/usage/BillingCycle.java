package leasegate.gitgate.core.usage;

import java.time.*;

/// GitHub's included Actions quota runs on the calendar month in UTC.
public record BillingCycle(Instant start, Instant end, Instant now) {

    public static BillingCycle at(Instant now) {
        var month = YearMonth.from(now.atZone(ZoneOffset.UTC));
        return new BillingCycle(month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
            month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant(), now);
    }

    public double elapsed() { return (double) Duration.between(start, now).toSeconds() / Duration.between(start, end).toSeconds(); }

    public long daysLeft() { return (Duration.between(now, end).toHours() + 23) / 24; }

    /// When the quota is gone if it keeps going as fast as so far; null when it lasts the month.
    public Instant runsOut(double used, double included) {
        if (used <= 0 || included <= 0) return null;
        var seconds = Duration.between(start, now).toSeconds() * included / used;
        var at = start.plusSeconds((long) Math.min(seconds, 1e10));
        return at.isBefore(end) ? at : null;
    }
}
