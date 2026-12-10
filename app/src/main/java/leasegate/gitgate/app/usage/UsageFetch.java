package leasegate.gitgate.app.usage;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

import leasegate.gitgate.core.*;
import leasegate.gitgate.core.usage.*;

/// Every organisation of every account that has a token: repository minutes from the API with the
/// token, quotas from the web session, all at once. One failure marks its own row; a quota that
/// cannot be read keeps the figure last saved. Everything read is saved.
public final class UsageFetch {

    public static synchronized void run(Settings s, Function<String, Optional<String>> token, CookieStore store, Consumer<OrgUsage> row, Consumer<String> note) {
        var before = new HashMap<String, OrgUsage>();
        UsageCache.load().rows().forEach(u -> before.put(u.account() + "/" + u.org(), u));
        var all = new ConcurrentHashMap<String, OrgUsage>(before);
        try (var accounts = Executors.newCachedThreadPool()) {
            for (var a : s.getAccount()) {
                var t = token.apply(a.getId());
                if (t.isEmpty()) { note.accept(a.getId() + ": no token"); continue; }
                accounts.submit(() -> {
                    try { account(a, t.get(), store, before, u -> { all.put(u.account() + "/" + u.org(), u); row.accept(u); }, note); }
                    catch (Throwable e) { note.accept(a.getId() + ": " + e.getMessage()); }
                });
            }
        }
        UsageCache.save(Instant.now(), all.values().stream().sorted(Comparator.comparing((OrgUsage u) -> u.account()).thenComparing(u -> u.org())).toList());
    }

    static void account(Account a, String token, CookieStore store, Map<String, OrgUsage> before, Consumer<OrgUsage> row, Consumer<String> note) throws Exception {
        // the account's own login first: its private repositories draw on a quota no organisation shows
        var own = UsageApi.get(token, "user").path("login").asText();
        var orgs = new ArrayList<String>(UsageApi.orgs(token));
        orgs.add(0, own);
        var rows = new LinkedHashMap<String, OrgUsage>();
        for (var org : orgs) {
            var old = before.get(a.getId() + "/" + org);
            var u = new OrgUsage().account(a.getId()).org(org).personal(org.equals(own)).problem("reading...");
            if (old != null) u.used(old.used()).included(old.included()).repos(old.repos());
            rows.put(org, u);
            row.accept(u);
        }
        Map<String, Discounts.Quota> quotas = Map.of();
        String why = "quota not read (signed in as an owner?)";
        if (a.getUsageProfile().isBlank()) why = "no usageProfile in settings.toml";
        else try { quotas = Quotas.of(a, orgs, own, store); }
        catch (Exception e) { why = e.getMessage(); note.accept(a.getId() + ": " + why); }
        for (var u : rows.values()) {
            var q = quotas.get(u.org());
            String problem = null;
            if (q != null) u.used(q.used()).included(q.included());
            else problem = u.known() ? "saved figure: " + why : why;
            row.accept(u.problem(problem));
        }
        try (var pool = Executors.newFixedThreadPool(6)) {
            rows.values().forEach(u -> pool.submit(() -> {
                try { u.repos(UsageApi.repos(token, u.isPersonal() ? "users/" + u.org() : "organizations/" + u.org(), Instant.now())); }
                catch (Exception e) {
                    // the API gives a personal account's breakdown only to a token with the `user` scope: the quota still shows
                    if (u.problem() == null && !u.isPersonal()) u.problem(e.getMessage());
                }
                row.accept(u);
            }));
        }
    }

    private UsageFetch() {}
}
