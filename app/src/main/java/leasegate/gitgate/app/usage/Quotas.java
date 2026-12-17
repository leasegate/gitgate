package leasegate.gitgate.app.usage;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import cdpai.curlimpersonate.Http;

import leasegate.gitgate.core.Account;
import leasegate.gitgate.core.usage.Discounts;

/// The included-quota figures of one account's organisations, all asked at once. With `usageCookie`
/// the requests are gitgate's own, with the kept cookie and a browser's TLS fingerprint, and the
/// browser is opened only to fetch a new cookie; without it they are made inside the browser.
final class Quotas {

    static Map<String, Discounts.Quota> of(Account a, List<String> orgs, String own, CookieStore store) throws Exception {
        var day = LocalDate.now(ZoneOffset.UTC);
        var paths = new LinkedHashMap<String, String>();
        orgs.forEach(o -> paths.put(o, o.equals(own) ? Discounts.ownPath(day.getYear(), day.getMonthValue()) : Discounts.path(o, day.getYear(), day.getMonthValue())));
        var out = new HashMap<String, Discounts.Quota>();
        if (!a.isUsageCookie()) {
            try (var browser = Cdp.github(a.getUsageProfile())) {
                var bodies = browser.get(List.copyOf(paths.values()));
                paths.forEach((org, path) -> Discounts.parse(bodies.getOrDefault(path, "")).ifPresent(q -> out.put(org, q)));
            }
            return out;
        }
        var kept = store.cookie(a.getId());
        kept.ifPresent(c -> out.putAll(direct(paths, c)));
        if (!out.isEmpty()) return out;
        String fresh;
        try (var browser = Cdp.github(a.getUsageProfile())) { fresh = browser.cookie(); }
        store.keep(a.getId(), fresh);
        return direct(paths, fresh);
    }

    static Map<String, Discounts.Quota> direct(Map<String, String> paths, String cookie) {
        var out = new ConcurrentHashMap<String, Discounts.Quota>();
        var headers = List.of("Accept: application/json", "X-Requested-With: XMLHttpRequest");
        try (var pool = Executors.newFixedThreadPool(6)) {
            paths.forEach((org, path) -> pool.submit(() -> {
                try {
                    var reply = Http.chrome152().get("https://github.com" + path, headers, cookie);
                    if (reply.status() == 200) Discounts.parse(reply.body()).ifPresent(q -> out.put(org, q));
                } catch (Exception e) { System.err.println("gitgate: quota of " + org + " not read: " + e.getMessage()); }
            }));
        }
        return out;
    }

    private Quotas() {}
}
