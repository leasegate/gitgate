package leasegate.gitgate.core.usage;

import java.util.List;

import datapotter.datahelper.Data;

/// One Maven Central organisation's month: releases (uploads), bytes and files published, against the
/// limit that applies to it -- a namespace's own limit when Sonatype granted one, else the default.
/// `limitReleases` 0 while nothing could be read (`problem` then says why).
@Data
public final class CentralUsage extends CentralUsage_A {
    public static final long MB = 1_000_000;

    String account;
    String org;
    long releases;
    long size;
    long files;
    long limitReleases;
    long limitSize;
    long limitFiles;
    /// The limit is a namespace's own (an exemption), granted on `granted`.
    boolean override;
    String granted;
    List<String> namespaces = List.of();
    String problem;

    public boolean known() { return limitReleases > 0; }

    static double share(long used, long limit) { return limit > 0 ? (double) used / limit : 0; }

    public double releaseShare() { return share(releases, limitReleases); }

    public double sizeShare() { return share(size, limitSize); }

    public double fileShare() { return share(files, limitFiles); }

    /// The share of whichever limit is nearest.
    public double worstShare() { return Math.max(releaseShare(), Math.max(sizeShare(), fileShare())); }

    /// Which limit is nearest: releases, size or files (releases when they tie).
    public String nearest() {
        return releaseShare() >= Math.max(sizeShare(), fileShare()) ? "releases" : sizeShare() >= fileShare() ? "size" : "files";
    }

    /// The nearest limit over the share of the month gone, as a percentage: above 100 runs out.
    public long pace(BillingCycle c) { return Math.round(100 * worstShare() / Math.max(c.elapsed(), 1.0 / 31)); }

    public long releasesLeft() { return Math.max(0, limitReleases - releases); }

    /// What the row shows beside the bars: the releases, and the size or the files when those are nearer.
    public String brief() {
        var rest = fileShare() > sizeShare() ? files + "/" + limitFiles + " files" : mb(size) + "/" + mb(limitSize) + " MB";
        return releases + "/" + limitReleases + " rel · " + rest;
    }

    public static String mb(long bytes) {
        var m = (double) bytes / MB;
        return m >= 10 || m == 0 ? String.valueOf(Math.round(m)) : String.format("%.1f", m);
    }
}
