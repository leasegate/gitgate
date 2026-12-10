package leasegate.gitgate.core.usage;

import java.util.List;

import datapotter.datahelper.Data;

/// One organisation's (or the account's own) quota: `used` and `included` are the dollars GitHub's billing page shows,
/// `included` 0 while the page could not be read (`problem` then says why). `repos` comes from the API.
@Data
public final class OrgUsage extends OrgUsage_A {
    public static final double LINUX = 0.006, WINDOWS = 0.010, MACOS = 0.062;

    String account;
    String org;
    /// The account's own login rather than an organisation: its billing page lives elsewhere.
    boolean personal;
    double used;
    double included;
    List<RepoMinutes> repos = List.of();
    String problem;

    public boolean known() { return included > 0; }

    public double usedShare() { return known() ? used / included : 0; }

    /// Share of the quota used over share of the month gone, as a percentage: above 100 runs out.
    public long pace(BillingCycle c) { return Math.round(100 * usedShare() / Math.max(c.elapsed(), 1.0 / 31)); }

    /// Minutes still free if all of it went to runners at this price.
    public long minutesLeft(double perMinute) { return (long) (Math.max(0, included - used) / perMinute); }
}
