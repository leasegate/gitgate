package leasegate.gitgate.app.usage;

import java.time.Instant;
import java.util.function.Predicate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import leasegate.gitgate.core.usage.*;

/// What `gitgate usage --json` prints: the saved figures together with what follows from them
/// (shares, pace, what is left, when it runs out), so a program decides without redoing the sums.
/// Shares are fractions (1.0 = the whole limit); pace is used over gone times 100, above 100 runs out;
/// `exhausted` says the limit is reached, `runsOut` (null when it lasts the month) when it will be at this rate.
public final class UsageJson {

    static final ObjectMapper M = new ObjectMapper();

    public static ObjectNode month(BillingCycle c) {
        return M.createObjectNode().put("start", c.start().toString()).put("end", c.end().toString())
            .put("elapsed", round(c.elapsed())).put("daysLeft", c.daysLeft());
    }

    public static ObjectNode actions(UsageCache.Saved s, Predicate<String> org, BillingCycle c) {
        var out = M.createObjectNode().put("read", time(s.read()));
        var orgs = out.putArray("orgs");
        s.rows().stream().filter(u -> org.test(u.org())).forEach(u -> {
            var n = orgs.addObject().put("account", u.account()).put("org", u.org()).put("personal", u.isPersonal())
                .put("known", u.known()).put("used", u.used()).put("included", u.included());
            if (u.known()) {
                var exhausted = u.usedShare() >= 1;
                n.put("usedShare", round(u.usedShare())).put("pace", u.pace(c)).put("exhausted", exhausted)
                    .put("runsOut", exhausted ? null : time(c.runsOut(u.used(), u.included())));
                n.putObject("minutesLeft").put("macos", u.minutesLeft(OrgUsage.MACOS)).put("windows", u.minutesLeft(OrgUsage.WINDOWS)).put("linux", u.minutesLeft(OrgUsage.LINUX));
            }
            n.put("problem", u.problem());
            var repos = n.putArray("repos");
            u.repos().forEach(r -> repos.addObject().put("repo", r.repo()).put("runner", r.runner()).put("minutes", r.minutes()).put("gross", r.gross()));
        });
        return out;
    }

    public static ObjectNode central(CentralCache.Saved s, Predicate<String> org, BillingCycle c) {
        var out = M.createObjectNode().put("read", time(s.read()));
        var orgs = out.putArray("orgs");
        s.rows().stream().filter(u -> org.test(u.org())).forEach(u -> {
            var n = orgs.addObject().put("account", u.account()).put("org", u.org()).put("known", u.known())
                .put("releases", u.releases()).put("limitReleases", u.limitReleases()).put("releasesLeft", u.releasesLeft())
                .put("size", u.size()).put("limitSize", u.limitSize()).put("files", u.files()).put("limitFiles", u.limitFiles());
            if (u.known()) {
                n.putObject("share").put("releases", round(u.releaseShare())).put("size", round(u.sizeShare())).put("files", round(u.fileShare()));
                var exhausted = u.worstShare() >= 1;
                n.put("nearest", u.nearest()).put("pace", u.pace(c)).put("exhausted", exhausted)
                    .put("runsOut", exhausted ? null : time(c.runsOut(u.worstShare() * 100, 100)));
            }
            n.put("ownLimit", u.override()).put("granted", u.granted());
            u.namespaces().forEach(n.putArray("namespaces")::add);
            n.put("problem", u.problem());
        });
        return out;
    }

    static double round(double share) { return Math.round(share * 10000) / 10000.0; }

    static String time(Instant t) { return t == null ? null : t.toString(); }

    private UsageJson() {}
}
