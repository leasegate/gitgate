package leasegate.gitgate.core;

import java.time.Instant;

import leasegate.gitgate.core.usage.*;

public class UsageTrial {
    public static void main(String[] args) {
        var c = BillingCycle.at(Instant.parse("2030-04-11T00:00:00Z"));
        check(Math.abs(c.elapsed() - 1.0 / 3) < 1e-9 && c.daysLeft() == 20, "cycle");
        var q = BillingText.parse("Included usage\nCompute\n$8.00 used / $12.00 included\n").orElseThrow();
        var o = new OrgUsage().used(q.used()).included(q.included());
        check(o.pace(c) == 200, "pace " + o.pace(c));
        check(o.minutesLeft(OrgUsage.MACOS) == 64, "mac " + o.minutesLeft(OrgUsage.MACOS));
        check(Instant.parse("2030-04-16T00:00:00Z").equals(c.runsOut(8, 12)), "runs out " + c.runsOut(8, 12));
        check(c.runsOut(1, 12) == null && BillingText.parse("nothing").isEmpty(), "none");
        System.out.println("UsageTrial OK");
    }

    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
