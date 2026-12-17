package leasegate.gitgate.app.usage;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import leasegate.gitgate.core.usage.*;

import static leasegate.gitgate.core.usage.CentralUsage.mb;

/// The text of one Maven Central organisation's detail view.
final class CentralDetail {

    static String of(CentralUsage u, BillingCycle c) {
        var out = new StringBuilder(u.org()).append("  (").append(u.account()).append(")\n");
        if (u.known()) {
            out.append(String.format("%d%% of the month gone · pace %d%n%n", Math.round(100 * c.elapsed()), u.pace(c)));
            out.append(String.format("Releases  %4d of %-6d %3d%%%n", u.releases(), u.limitReleases(), Math.round(100 * u.releaseShare())));
            out.append(String.format("Size      %4s of %-6s %3d%%   (MB)%n", mb(u.size()), mb(u.limitSize()), Math.round(100 * u.sizeShare())));
            out.append(String.format("Files     %4d of %-6d %3d%%%n%n", u.files(), u.limitFiles(), Math.round(100 * u.fileShare())));
            out.append(u.override() ? "Limit: the namespace's own (an exemption" + (u.granted() == null ? "" : ", granted " + u.granted().substring(0, 10)) + ").\n"
                : "Limit: Maven Central's default.\n");
            out.append(u.releasesLeft() == 0 ? "No release left this month: the next one waits for the 1st (or a higher limit from Sonatype).\n"
                : u.releasesLeft() + " release(s) left. One upload is one release, however many artifacts it carries: batch them.\n");
            var at = c.runsOut(u.worstShare() * 100, 100);
            if (u.releasesLeft() > 0) out.append(at == null ? "At this rate it lasts the month.\n"
                : "At this rate the nearest limit is reached on about " + DateTimeFormatter.ofPattern("d MMMM").format(at.atZone(ZoneId.systemDefault())) + ".\n");
        }
        if (u.problem() != null) out.append(u.problem()).append('\n');
        out.append("\nNamespaces: ").append(u.namespaces().isEmpty() ? "none" : String.join(", ", u.namespaces())).append('\n');
        out.append("Snapshots do not count towards these limits.\n");
        return out.toString();
    }
}
