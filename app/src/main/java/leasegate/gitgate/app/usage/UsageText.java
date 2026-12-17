package leasegate.gitgate.app.usage;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

import leasegate.gitgate.core.usage.*;

/// What `gitgate usage` prints: one line per organisation, worst pace first.
public final class UsageText {

    public static String table(UsageCache.Saved saved) {
        if (saved.read() == null) return "GitHub Actions: nothing read this month yet: gitgate usage --actions --refresh\n";
        var c = BillingCycle.at(Instant.now());
        var out = new StringBuilder(String.format("GitHub Actions, read %s, %d%% of the month gone, %d days left%n",
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(saved.read().atZone(ZoneId.systemDefault())), Math.round(100 * c.elapsed()), c.daysLeft()));
        out.append(String.format("%-4s %-24s %-16s %5s %10s%n", "acct", "organisation", "used", "pace", "mac min"));
        saved.rows().stream().sorted(Comparator.comparing((OrgUsage u) -> -u.pace(c)).thenComparing(u -> u.org())).forEach(u -> out.append(u.known()
            ? String.format("%-4s %-24s $%5.2f of $%-5.2f %5d %10d%s%n", u.account(), u.isPersonal() ? u.org() + " (own)" : u.org(), u.used(), u.included(), u.pace(c), u.minutesLeft(OrgUsage.MACOS), u.problem() == null ? "" : "  (" + u.problem() + ")")
            : String.format("%-4s %-24s %s%n", u.account(), u.isPersonal() ? u.org() + " (own)" : u.org(), u.problem())));
        return out.toString();
    }

    /// One line per Maven Central organisation, worst pace first; those with no release on one line.
    public static String central(CentralCache.Saved saved) {
        if (saved.read() == null) return "Maven Central: nothing read this month yet: gitgate usage --central --refresh\n";
        var c = BillingCycle.at(Instant.now());
        var out = new StringBuilder(String.format("Maven Central, read %s, %d%% of the month gone, %d days left%n",
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(saved.read().atZone(ZoneId.systemDefault())), Math.round(100 * c.elapsed()), c.daysLeft()));
        out.append(String.format("%-4s %-18s %-9s %-13s %-11s %5s%n", "acct", "organisation", "releases", "MB", "files", "pace"));
        var none = new ArrayList<String>();
        saved.rows().stream().sorted(Comparator.comparing((CentralUsage u) -> -u.pace(c)).thenComparing(u -> u.org())).forEach(u -> {
            if (!u.known()) out.append(String.format("%-4s %-18s %s%n", u.account(), u.org(), u.problem()));
            else if (u.releases() == 0 && u.problem() == null) none.add(u.org());
            else out.append(String.format("%-4s %-18s %-9s %-13s %-11s %5d%s%s%n", u.account(), u.org(), u.releases() + "/" + u.limitReleases(),
                CentralUsage.mb(u.size()) + "/" + CentralUsage.mb(u.limitSize()), u.files() + "/" + u.limitFiles(), u.pace(c),
                u.override() ? "  own limit" : "", u.problem() == null ? "" : "  (" + u.problem() + ")"));
        });
        if (!none.isEmpty()) out.append("no release yet: ").append(String.join(", ", none)).append('\n');
        return out.toString();
    }

    private UsageText() {}
}
