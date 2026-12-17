package leasegate.gitgate.app.usage;

import java.nio.file.*;
import java.time.Instant;
import java.util.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import leasegate.gitgate.core.Places;
import leasegate.gitgate.core.usage.*;

/// The last Maven Central figures read, in `~/leasegate/gitgate/central.json`: no secret in it. The
/// window opens from it at once, and `gitgate usage --central` prints it.
public final class CentralCache {

    static final ObjectMapper M = new ObjectMapper();

    public record Saved(Instant read, List<CentralUsage> rows) {}

    public static Path file() { return Places.home().resolve("central.json"); }

    public static synchronized void save(Instant read, Collection<CentralUsage> rows) {
        var root = M.createObjectNode().put("read", read.toString());
        var all = root.putArray("orgs");
        for (var u : rows) {
            var n = all.addObject().put("account", u.account()).put("org", u.org()).put("releases", u.releases()).put("size", u.size()).put("files", u.files())
                .put("limitReleases", u.limitReleases()).put("limitSize", u.limitSize()).put("limitFiles", u.limitFiles())
                .put("override", u.override()).put("granted", u.granted()).put("problem", u.problem());
            u.namespaces().forEach(n.putArray("namespaces")::add);
        }
        try { Files.writeString(file(), M.writerWithDefaultPrettyPrinter().writeValueAsString(root)); }
        catch (Exception e) { System.err.println("gitgate: Maven Central usage not saved: " + e.getMessage()); }
    }

    /// Empty rows and no time when nothing was saved this month.
    public static synchronized Saved load() {
        try {
            var root = M.readTree(Files.readString(file()));
            var read = Instant.parse(root.path("read").asText());
            if (read.isBefore(BillingCycle.at(Instant.now()).start())) return new Saved(null, List.of());
            var rows = new ArrayList<CentralUsage>();
            root.path("orgs").forEach(n -> rows.add(row(n)));
            return new Saved(read, rows);
        } catch (Exception e) { return new Saved(null, List.of()); }
    }

    static CentralUsage row(JsonNode n) {
        var names = new ArrayList<String>();
        n.path("namespaces").forEach(s -> names.add(s.asText()));
        return new CentralUsage().account(n.path("account").asText()).org(n.path("org").asText()).releases(n.path("releases").asLong())
            .size(n.path("size").asLong()).files(n.path("files").asLong()).limitReleases(n.path("limitReleases").asLong())
            .limitSize(n.path("limitSize").asLong()).limitFiles(n.path("limitFiles").asLong()).override(n.path("override").asBoolean())
            .granted(text(n, "granted")).problem(text(n, "problem")).namespaces(names);
    }

    static String text(JsonNode n, String field) { return n.path(field).isTextual() ? n.path(field).asText() : null; }

    private CentralCache() {}
}
