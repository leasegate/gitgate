package leasegate.gitgate.core;

import java.time.Instant;

import leasegate.gitgate.core.usage.*;

/// The Central Portal's usage answers, in their real shape with invented figures: the default limit,
/// a namespace's own limit winning over it, a signed-out answer, and the pace against the month.
public class CentralTrial {
    public static void main(String[] args) {
        var c = BillingCycle.at(Instant.parse("2030-04-11T00:00:00Z"));
        var orgs = CentralMetrics.orgs("[{\"orgName\":\"alpha\",\"displayName\":\"Alpha\"},{\"orgName\":\"beta\",\"displayName\":\"Beta\"}]").orElseThrow();
        check(orgs.equals(java.util.List.of("alpha", "beta")), "orgs " + orgs);
        check(CentralMetrics.orgs("{\"error\":\"unauthorized\"}").isEmpty() && CentralMetrics.orgs("<html>").isEmpty(), "signed out");

        var limit = "\"limit\":{\"releaseSize\":8.0E+7,\"releaseCount\":7,\"fileCount\":1000}";
        var plain = CentralMetrics.of("a", "alpha", "{\"totalReleaseSize\":20000000,\"totalFileCount\":60,\"totalReleaseCount\":2,"
            + "\"namespaceMetrics\":[{\"namespace\":\"io.github.alpha\",\"releaseCount\":2,\"hasOwnLimit\":false}]," + limit + "}").orElseThrow();
        check(plain.limitReleases() == 7 && plain.limitSize() == 80_000_000 && !plain.override(), "default limit");
        check(plain.brief().equals("2/7 rel · 20/80 MB"), "brief " + plain.brief());
        check(plain.pace(c) == 86, "pace " + plain.pace(c));
        check(plain.releasesLeft() == 5 && plain.namespaces().equals(java.util.List.of("io.github.alpha")), "left");

        var own = CentralMetrics.of("a", "beta", "{\"totalReleaseSize\":108000000,\"totalFileCount\":900,\"totalReleaseCount\":7,"
            + "\"namespaceMetrics\":[{\"namespace\":\"io.github.beta\",\"hasOwnLimit\":true,\"ownLimit\":{\"releaseSize\":1.5E+8,\"releaseCount\":7,\"fileCount\":1000},"
            + "\"grantedAt\":\"2030-03-01T06:00:00Z\"}]," + limit + "}").orElseThrow();
        check(own.override() && own.limitSize() == 150_000_000 && own.granted().startsWith("2030-03-01"), "own limit wins");
        check(own.releasesLeft() == 0 && own.worstShare() == 1.0 && own.pace(c) == 300, "used up " + own.pace(c));
        check(own.brief().equals("7/7 rel · 900/1000 files"), "files nearer " + own.brief());
        check(plain.nearest().equals("releases") && own.nearest().equals("releases"), "nearest releases");
        var files = new CentralUsage().releases(1).limitReleases(7).size(1).limitSize(80_000_000).files(900).limitFiles(1000);
        var size = new CentralUsage().releases(1).limitReleases(7).size(70_000_000).limitSize(80_000_000).files(10).limitFiles(1000);
        check(files.nearest().equals("files") && size.nearest().equals("size"), "nearest files, size");
        check(CentralMetrics.of("a", "x", "{\"message\":\"no\"}").isEmpty(), "not usage");
        check(CentralMetrics.path("alpha").equals("/api/internal/publisher/usage-metrics/orgs/alpha?period=current_month"), "path");
        System.out.println("CentralTrial OK");
    }

    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
