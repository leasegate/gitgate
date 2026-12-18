package leasegate.gitgate.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/// Before a push, every commit being sent (see Outgoing) must carry the identity of the account
/// pushing it -- as author and as committer. A commit made as one account and pushed by another puts
/// the first account's name on the second's repository for good: a force-push deletes nothing.
/// Returns the commits that do not match; an empty list means go ahead.
public final class IdentityGuard {

    public record Stranger(String commit, String author, String committer) {}

    static final int MAX = 20;

    public static List<Stranger> scan(String git, Path repo, Set<String> allowedEmails, List<String> tips) {
        var out = new ArrayList<Stranger>();
        try {
            Outgoing.log(git, repo, tips, List.of("--format=%h%x09%an <%ae>%x09%ae%x09%cn <%ce>%x09%ce"), line -> {
                var f = line.split("\t", -1);
                if (f.length < 5) return;
                if ((!allowed(allowedEmails, f[2]) || !allowed(allowedEmails, f[4])) && out.size() < MAX) out.add(new Stranger(f[0], f[1], f[3]));
            });
        } catch (Exception e) {
            return List.of(new Stranger("?", "(scan failed: " + e.getMessage() + ")", ""));
        }
        return out;
    }

    static boolean allowed(Set<String> allowed, String email) { return allowed.stream().anyMatch(a -> a.equalsIgnoreCase(email)); }

    private IdentityGuard() {}
}
