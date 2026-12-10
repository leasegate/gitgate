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
        for (var a : s.getAccount()) {
            var t = token.apply(a.getId());
            if (t.isEmpty()) { note.accept(a.getId() + ": no token"); continue; }
            try { account(a, t.get(), row, note); }
            catch (Exception e) { note.accept(a.getId() + ": " + e.getMessage()); }
        }
    }

    static void account(Account a, String token, Consumer<OrgUsage> row, Consumer<String> note) throws Exception {
        var rows = new ArrayList<OrgUsage>();
        for (var org : UsageApi.orgs(token)) {
            var u = new OrgUsage().account(a.getId()).org(org);
            try { u.repos(UsageApi.repos(token, org, Instant.now())); }
            catch (Exception e) { u.problem(e.getMessage()); }
            rows.add(u);
        }
        if (a.getUsageProfile().isBlank()) { note.accept(a.getId() + ": no usageProfile in settings.toml, so no quota figures"); rows.forEach(row); return; }
        try (var browser = new Cdp(a.getUsageProfile())) {
            for (var u : rows) {
                note.accept("reading " + u.org() + "...");
                try {
                    var q = BillingText.parse(browser.text("https://github.com/organizations/" + u.org() + "/settings/billing", "used / $"));
                    if (q.isPresent()) u.used(q.get().used()).included(q.get().included());
                    else u.problem("no quota line on the billing page (signed in as an owner?)");
                } catch (Exception e) { u.problem(e.getMessage()); }
                row.accept(u);
            }
        } catch (Exception e) {
            note.accept(a.getId() + ": " + e.getMessage());
            rows.stream().filter(u -> !u.known()).forEach(row);
        }
    }

    private UsageFetch() {}
}
