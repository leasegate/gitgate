package leasegate.gitgate.app.usage;

import java.time.Instant;
import java.util.*;
import java.util.function.*;

import leasegate.gitgate.core.*;
import leasegate.gitgate.core.usage.*;

/// Every organisation of every account that has a token: repositories from the API first (quick),
/// then each quota from the billing page. One failure marks its own row and the rest go on.
public final class UsageFetch {

    public static void run(Settings s, Function<String, Optional<String>> token, Consumer<OrgUsage> row, Consumer<String> note) {
        var threads = new ArrayList<Thread>();
        for (var a : s.getAccount()) {
            var t = token.apply(a.getId());
            if (t.isEmpty()) { note.accept(a.getId() + ": no token"); continue; }
            threads.add(Thread.ofPlatform().daemon().name("gitgate-usage-" + a.getId()).start(() -> {
                try { account(a, t.get(), row, note); }
                catch (Exception e) { note.accept(a.getId() + ": " + e.getMessage()); }
            }));
        }
        threads.forEach(x -> { try { x.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } });
    }

    static void account(Account a, String token, Consumer<OrgUsage> row, Consumer<String> note) throws Exception {
        var rows = UsageApi.orgs(token).stream().map(org -> new OrgUsage().account(a.getId()).org(org).problem("reading...")).toList();
        rows.forEach(row);
        var quotas = !a.getUsageProfile().isBlank();
        if (!quotas) note.accept(a.getId() + ": no usageProfile in settings.toml, so no quota figures");
        try (var browser = quotas ? new Cdp(a.getUsageProfile()) : null) {
            for (var u : rows) {
                note.accept("reading " + u.org() + "...");
                String problem = null;
                try {
                    u.repos(UsageApi.repos(token, u.org(), Instant.now()));
                    if (quotas) {
                        var q = BillingText.parse(browser.text("https://github.com/organizations/" + u.org() + "/settings/billing", "used / $"));
                        if (q.isPresent()) u.used(q.get().used()).included(q.get().included());
                        else problem = "no quota line on the billing page (signed in as an owner?)";
                    }
                } catch (Exception e) { problem = e.getMessage(); }
                row.accept(u.problem(problem));
            }
        } catch (Exception e) {
            note.accept(a.getId() + ": " + e.getMessage());
            rows.stream().filter(u -> !u.known()).forEach(u -> row.accept(u.problem("quota not read")));
        }
    }

    private UsageFetch() {}
}
