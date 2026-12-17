package leasegate.gitgate.app.usage;

import java.util.function.Consumer;

import javafx.scene.Node;

import leasegate.gitgate.core.SettingsStore;
import leasegate.gitgate.core.usage.*;

/// Maven Central: each organisation's releases, size and files this month against its limit.
class CentralTab extends UsageTab<CentralUsage> {

    CookieStore store;

    CentralTab() { super("Maven Central"); }

    @Override void restore() {
        var saved = CentralCache.load();
        saved.rows().forEach(u -> rows.put(key(u), u));
        if (saved.read() != null) read = saved.read();
    }

    @Override String key(CentralUsage u) { return u.account() + "/" + u.org(); }
    @Override String name(CentralUsage u) { return u.org(); }
    @Override boolean known(CentralUsage u) { return u.known(); }
    @Override boolean unused(CentralUsage u) { return u.releases() == 0; }
    @Override long pace(CentralUsage u, BillingCycle c) { return u.pace(c); }
    @Override Node row(CentralUsage u, BillingCycle c) { return CentralRow.of(u, c); }
    @Override String detail(CentralUsage u, BillingCycle c) { return CentralDetail.of(u, c); }
    @Override String headline(BillingCycle c) { return "Maven Central releases"; }
    @Override String unusedWords() { return "with no release"; }

    @Override String legend() {
        return "Green: nearest limit used (releases, size or files) · blue: month gone · big number: used over gone, above 100 runs out · Enter details · B usage page";
    }

    @Override String page(CentralUsage u) { return CentralMetrics.PAGE; }

    @Override void fetch(Consumer<CentralUsage> row, Consumer<String> note) {
        CentralFetch.run(SettingsStore.load(), store, row, note);
    }
}
