package leasegate.gitgate.app.usage;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import leasegate.gitgate.core.usage.*;

/// The text of one organisation's detail view.
final class UsageDetail {

    static String of(OrgUsage u, BillingCycle c) {
        var out = new StringBuilder(u.org()).append("  (").append(u.account()).append(")\n");
        if (u.known()) {
            out.append(String.format("used $%.2f of $%.2f · %d%% of the month gone · pace %d%n%n", u.used(), u.included(), Math.round(100 * c.elapsed()), u.pace(c)));
            out.append(String.format("Left, if spent on only one OS:  macOS %d min · Windows %d min · Linux %d min%n",
                u.minutesLeft(OrgUsage.MACOS), u.minutesLeft(OrgUsage.WINDOWS), u.minutesLeft(OrgUsage.LINUX)));
            var out0 = c.runsOut(u.used(), u.included());
            out.append(out0 == null ? "At this rate it lasts the month.\n"
                : "At this rate it runs out on about " + DateTimeFormatter.ofPattern("d MMMM").format(out0.atZone(ZoneId.systemDefault())) + ".\n");
        }
        if (u.problem() != null) out.append(u.problem()).append('\n');
        out.append("\nMinutes this month by repository (public repositories included):\n");
        if (u.repos().isEmpty()) out.append("  none\n");
        u.repos().forEach(r -> out.append(String.format("  %-28s %-18s %6.0f min  $%.2f%n", r.repo(), r.runner(), r.minutes(), r.gross())));
        return out.toString();
    }
}
