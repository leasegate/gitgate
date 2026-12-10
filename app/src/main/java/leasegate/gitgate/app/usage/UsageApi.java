package leasegate.gitgate.app.usage;

import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import leasegate.gitgate.core.usage.RepoMinutes;

/// Read-only GitHub API calls with an account's everyday token.
final class UsageApi {

    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    static final ObjectMapper M = new ObjectMapper();

    static JsonNode get(String token, String path) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("https://api.github.com/" + path)).timeout(Duration.ofSeconds(20))
            .header("Authorization", "Bearer " + token).header("Accept", "application/vnd.github+json").GET().build();
        var res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IllegalStateException("GitHub answered " + res.statusCode()
            + (res.statusCode() == 401 ? " (token wrong or expired)" : res.statusCode() == 403 || res.statusCode() == 404 ? " (no billing access for this login)" : ""));
        return M.readTree(res.body());
    }

    static List<String> orgs(String token) throws Exception {
        var out = new ArrayList<String>();
        for (var page = 1; page <= 5; page++) {
            var some = get(token, "user/orgs?per_page=100&page=" + page);
            some.forEach(o -> out.add(o.path("login").asText()));
            if (some.size() < 100) break;
        }
        return out;
    }

    static List<RepoMinutes> repos(String token, String org, Instant now) throws Exception {
        var day = now.atZone(ZoneOffset.UTC);
        var sums = new LinkedHashMap<String, RepoMinutes>();
        for (var i : get(token, "organizations/" + org + "/settings/billing/usage?year=" + day.getYear() + "&month=" + day.getMonthValue()).path("usageItems")) {
            if (!i.path("unitType").asText().equalsIgnoreCase("Minutes")) continue;
            var repo = i.path("repositoryName").asText();
            var runner = i.path("sku").asText().replaceFirst("^Actions ", "");
            var row = sums.computeIfAbsent(repo + "\n" + runner, k -> new RepoMinutes().repo(repo).runner(runner));
            row.minutes(row.minutes() + i.path("quantity").asDouble()).gross(row.gross() + i.path("grossAmount").asDouble());
        }
        return sums.values().stream().sorted(Comparator.comparing((RepoMinutes r) -> r.repo()).thenComparing(r -> -r.gross())).toList();
    }
}
