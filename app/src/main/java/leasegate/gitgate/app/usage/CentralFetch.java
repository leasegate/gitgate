package leasegate.gitgate.app.usage;

import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

import leasegate.gitgate.core.*;
import leasegate.gitgate.core.usage.*;

/// The Maven Central month of every organisation of each account that names a `centralProfile`.
/// One failure marks that account's rows and keeps the figures last saved. Everything read is saved.
public final class CentralFetch {

    public static synchronized void run(Settings s, CookieStore store, Consumer<CentralUsage> row, Consumer<String> note) {
        if (s.getAccount().stream().allMatch(a -> a.getCentralProfile().isBlank())) note.accept("no account names a centralProfile (the browser profile signed in to central.sonatype.com) in settings.toml");
        var all = new LinkedHashMap<String, CentralUsage>();
        CentralCache.load().rows().forEach(u -> all.put(u.account() + "/" + u.org(), u));
        for (var a : s.getAccount()) {
            if (a.getCentralProfile().isBlank()) continue;
            try {
                var bodies = CentralWeb.read(a.getCentralProfile(), store.cookie(a.getId()), c -> store.keep(a.getId(), c));
                all.keySet().removeIf(k -> k.startsWith(a.getId() + "/"));
                for (var org : CentralMetrics.orgs(bodies.get(CentralMetrics.ORGS)).orElseThrow()) {
                    var u = CentralMetrics.of(a.getId(), org, bodies.getOrDefault(CentralMetrics.path(org), ""))
                        .orElseGet(() -> new CentralUsage().account(a.getId()).org(org).problem("not read"));
                    all.put(a.getId() + "/" + org, u);
                    row.accept(u);
                }
            } catch (Exception e) {
                note.accept(a.getId() + ": " + e.getMessage());
                all.values().stream().filter(u -> u.account().equals(a.getId())).forEach(u -> row.accept(u.problem("saved figure: " + e.getMessage())));
            }
        }
        CentralCache.save(Instant.now(), all.values());
    }

    private CentralFetch() {}
}
