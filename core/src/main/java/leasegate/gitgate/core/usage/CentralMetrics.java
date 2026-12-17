package leasegate.gitgate.core.usage;

import java.util.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/// The Central Portal's own usage requests, answered only to a signed-in web session: the
/// organisations of the sign-in, then each one's month. There is no documented API for them.
public final class CentralMetrics {

    static final ObjectMapper M = new ObjectMapper();
    public static final String HOST = "central.sonatype.com", PAGE = "https://" + HOST + "/publishing/usage",
        ORGS = "/api/internal/publisher/usage-metrics/orgs?period=current_month";

    public static String path(String org) { return "/api/internal/publisher/usage-metrics/orgs/" + org + "?period=current_month"; }

    /// The organisation names, or empty when the answer is not the list (signed out).
    public static Optional<List<String>> orgs(String json) {
        try {
            var root = M.readTree(json);
            if (!root.isArray()) return Optional.empty();
            var out = new ArrayList<String>();
            root.forEach(o -> out.add(o.path("orgName").asText()));
            return Optional.of(out);
        } catch (Exception notJson) { return Optional.empty(); }
    }

    /// One organisation's month. A namespace's own limit, when Sonatype granted one, wins over the default.
    public static Optional<CentralUsage> of(String account, String org, String json) {
        try {
            var root = M.readTree(json);
            if (!root.has("limit")) return Optional.empty();
            var u = new CentralUsage().account(account).org(org).releases(root.path("totalReleaseCount").asLong())
                .size(root.path("totalReleaseSize").asLong()).files(root.path("totalFileCount").asLong());
            var limit = root.path("limit");
            var names = new ArrayList<String>();
            for (var n : root.path("namespaceMetrics")) {
                names.add(n.path("namespace").asText());
                if (n.path("hasOwnLimit").asBoolean() && !u.override()) {
                    limit = n.path("ownLimit");
                    u.override(true).granted(n.path("grantedAt").asText(null));
                }
            }
            return Optional.of(limits(u, limit).namespaces(names));
        } catch (Exception notJson) { return Optional.empty(); }
    }

    static CentralUsage limits(CentralUsage u, JsonNode limit) {
        return u.limitReleases(limit.path("releaseCount").asLong()).limitSize(limit.path("releaseSize").asLong()).limitFiles(limit.path("fileCount").asLong());
    }

    private CentralMetrics() {}
}
