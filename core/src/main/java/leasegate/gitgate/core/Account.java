package leasegate.gitgate.core;

import java.util.List;

import datapotter.datahelper.Data;

/// One GitHub identity: who commits, which folders and organisations are its own, and how its SSH
/// key is reached -- `gate` (the gitgate tray's agent; the key never leaves it) or the path of a key
/// file (the old way, readable by every program; kept only to migrate from). `forbidden` holds
/// regular expressions that must never appear in anything pushed under this account. `alsoEmails`
/// are further addresses this account's own commits may carry (a GitHub noreply address).
@Data
public final class Account extends Account_A {
    String id;
    String name;
    String description;
    String userName;
    String userEmail;
    List<String> alsoEmails = List.of();
    List<String> orgs = List.of();
    List<String> paths = List.of();
    List<String> pathRegex = List.of();
    String ssh = "gate";
    /// The browser profile (under cdpgate) signed in to this account on github.com, for the billing
    /// page that "Actions usage" reads. Empty: that account shows its usage without quotas.
    String usageProfile = "";
    /// true: the profile's github.com login cookie is kept in gitgate's vault and the billing figures are
    /// asked for directly, the browser needed only when it expires. It is a full login to the account.
    /// false (default): the request is made inside the browser and the cookie never leaves it.
    boolean usageCookie = false;
    /// The browser profile (under cdpgate) signed in to central.sonatype.com, for the Maven Central
    /// usage of every organisation of that sign-in. Its session cookie is kept in gitgate's vault and
    /// the browser is opened only to renew it. Empty: no Maven Central usage for this account.
    String centralProfile = "";
    List<String> forbidden = List.of();
    /// Matches of `forbidden` that are not what the term is meant for, each for one repository only.
    List<FalseMatch> falseMatches = List.of();
    /// Regular expressions over file paths that must never be pushed under this account (a file
    /// added or changed in an unpushed commit).
    List<String> forbiddenPaths = List.of();

    public boolean viaGate() { return ssh == null || ssh.isBlank() || ssh.equalsIgnoreCase("gate"); }

    /// The declared false matches that count in a push to this repository (`org/name`).
    public List<FalseMatch> falseMatchesIn(String repo) {
        return falseMatches.stream().filter(f -> f.defect(this).isEmpty() && f.getRepo().equalsIgnoreCase(repo)).toList();
    }

    /// Every address this account's own commits may carry.
    public java.util.Set<String> ownEmails() {
        var out = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        if (userEmail != null) out.add(userEmail);
        out.addAll(alsoEmails);
        return out;
    }
}
