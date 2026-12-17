package leasegate.gitgate.app.usage;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

import cdpai.curlimpersonate.Http;

import leasegate.gitgate.core.usage.CentralMetrics;

import static leasegate.gitgate.core.usage.CentralMetrics.*;

/// The Central Portal's usage answers of one sign-in: path to body, the organisation list under
/// `ORGS`. With the kept session cookie the requests are gitgate's own, with a browser's TLS
/// fingerprint; when that is refused, one tab of the profile asks them itself and the session it
/// then holds is kept for the next time.
final class CentralWeb {

    /// The session: an access token for a day and the session it renews from.
    static boolean session(String name) { return name.equals("auth0AccessToken") || name.startsWith("appSession"); }

    static final List<String> HEADERS = List.of("Accept: application/json", "Referer: " + PAGE, "Sec-Fetch-Dest: empty", "Sec-Fetch-Mode: cors",
        "Sec-Fetch-Site: same-origin", "Upgrade-Insecure-Requests:", "Sec-Fetch-User:", "Cache-Control:");

    static Map<String, String> read(String profile, Optional<String> kept, Consumer<String> keep) throws Exception {
        if (kept.isPresent()) {
            var direct = direct(kept.get());
            if (direct.isPresent()) return direct.get();
        }
        try (var browser = new Cdp("gitgate-central", profile, HOST, PAGE)) {
            var orgs = browser.get(List.of(ORGS));
            var names = CentralMetrics.orgs(orgs.getOrDefault(ORGS, "")).orElseThrow(() -> new IllegalStateException("profile " + profile + " is not signed in to " + HOST));
            var out = new HashMap<>(browser.get(names.stream().map(CentralMetrics::path).toList()));
            out.putAll(orgs);
            keep.accept(browser.cookie(CentralWeb::session));
            return out;
        }
    }

    /// Empty when the session is not accepted any more.
    static Optional<Map<String, String>> direct(String cookie) {
        var orgs = get(ORGS, cookie);
        var names = CentralMetrics.orgs(orgs);
        if (names.isEmpty()) return Optional.empty();
        var out = new ConcurrentHashMap<String, String>();
        out.put(ORGS, orgs);
        try (var pool = Executors.newFixedThreadPool(6)) {
            names.get().forEach(org -> pool.submit(() -> out.put(path(org), get(path(org), cookie))));
        }
        return Optional.of(out);
    }

    static String get(String path, String cookie) {
        try {
            var reply = Http.chrome152().get("https://" + HOST + path, HEADERS, cookie);
            if (reply.status() == 200) return reply.body();
            System.err.println("gitgate: " + HOST + " answered " + reply.status() + " to " + path);
        } catch (Exception e) { System.err.println("gitgate: " + path + " not read: " + e.getMessage()); }
        return "";
    }

    private CentralWeb() {}
}
