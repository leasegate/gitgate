package leasegate.gitgate.app.usage;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;

import leasegate.gitgate.core.usage.*;

/// What `gitgate usage` prints: one line per organisation, worst pace first.
public final class UsageText {

    public static String table(UsageCache.Saved saved) {
        if (saved.read() == null) return "nothing read this month yet: gitgate usage --refresh\n";
        var c = BillingCycle.at(Instant.now());
        var out = new StringBuilder(String.format("read %s · %d%% of the month gone · %d days left%n",
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(saved.read().atZone(ZoneId.systemDefault())), Math.round(100 * c.elapsed()), c.daysLeft()));
        out.append(String.format("%-4s %-24s %-16s %5s %10s%n", "acct", "organisation", "used", "pace", "mac min"));
        saved.rows().stream().sorted(Comparator.comparing((OrgUsage u) -> -u.pace(c)).thenComparing(u -> u.org())).forEach(u -> out.append(u.known()
            ? String.format("%-4s %-24s $%5.2f of $%-5.2f %5d %10d%s%n", u.account(), u.isPersonal() ? u.org() + " (own)" : u.org(), u.used(), u.included(), u.pace(c), u.minutesLeft(OrgUsage.MACOS), u.problem() == null ? "" : "  (" + u.problem() + ")")
            : String.format("%-4s %-24s %s%n", u.account(), u.isPersonal() ? u.org() + " (own)" : u.org(), u.problem())));
        return out.toString();
    }

    private UsageText() {}
}
