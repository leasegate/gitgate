package leasegate.gitgate.app.usage;

import java.nio.file.*;
import java.time.Instant;
import java.util.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import leasegate.gitgate.core.Places;
import leasegate.gitgate.core.usage.*;

/// The last figures read, in `~/leasegate/gitgate/usage.json`: no secret in it. The window opens
/// from it at once, and `gitgate usage` prints it.
public final class UsageCache {

    static final ObjectMapper M = new ObjectMapper();

    public record Saved(Instant read, List<OrgUsage> rows) {}

    static Path file() { return Places.home().resolve("usage.json"); }

    public static synchronized void save(Instant read, Collection<OrgUsage> rows) {
        var root = M.createObjectNode().put("read", read.toString());
        var all = root.putArray("orgs");
        for (var u : rows) {
            var n = all.addObject().put("account", u.account()).put("org", u.org()).put("personal", u.isPersonal()).put("used", u.used()).put("included", u.included()).put("problem", u.problem());
            var repos = n.putArray("repos");
            u.repos().forEach(r -> repos.addObject().put("repo", r.repo()).put("runner", r.runner()).put("minutes", r.minutes()).put("gross", r.gross()));
        }
        try { Files.writeString(file(), M.writerWithDefaultPrettyPrinter().writeValueAsString(root)); }
        catch (Exception e) { System.err.println("gitgate: usage not saved: " + e.getMessage()); }
    }

    /// Empty rows and no time when nothing was saved this billing month.
    public static synchronized Saved load() {
        try {
            var root = M.readTree(Files.readString(file()));
            var read = Instant.parse(root.path("read").asText());
            if (read.isBefore(BillingCycle.at(Instant.now()).start())) return new Saved(null, List.of());
            var rows = new ArrayList<OrgUsage>();
            for (var n : root.path("orgs")) {
                var repos = new ArrayList<RepoMinutes>();
                n.path("repos").forEach(r -> repos.add(new RepoMinutes().repo(r.path("repo").asText()).runner(r.path("runner").asText())
                    .minutes(r.path("minutes").asDouble()).gross(r.path("gross").asDouble())));
                rows.add(new OrgUsage().account(n.path("account").asText()).org(n.path("org").asText()).personal(n.path("personal").asBoolean()).used(n.path("used").asDouble())
                    .included(n.path("included").asDouble()).problem(n.path("problem").isNull() ? null : n.path("problem").asText()).repos(repos));
            }
            return new Saved(read, rows);
        } catch (Exception e) { return new Saved(null, List.of()); }
    }
}
