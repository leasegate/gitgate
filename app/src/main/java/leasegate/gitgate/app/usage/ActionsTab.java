package leasegate.gitgate.app.usage;

import java.util.Optional;
import java.util.function.*;

import javafx.scene.Node;

import leasegate.gitgate.core.SettingsStore;
import leasegate.gitgate.core.usage.*;

/// GitHub Actions: each organisation's included quota against the month, minutes per repository.
final class ActionsTab extends UsageTab<OrgUsage> {

    Function<String, Optional<String>> token = id -> Optional.empty();
    CookieStore store;

    ActionsTab() { super("Actions"); }

    @Override void restore() {
        var saved = UsageCache.load();
        saved.rows().forEach(u -> rows.put(key(u), u));
        if (saved.read() != null) read = saved.read();
    }

    @Override String key(OrgUsage u) { return u.account() + "/" + u.org(); }
    @Override String name(OrgUsage u) { return u.org(); }
    @Override boolean known(OrgUsage u) { return u.known(); }
    @Override boolean unused(OrgUsage u) { return u.used() == 0; }
    @Override long pace(OrgUsage u, BillingCycle c) { return u.pace(c); }
    @Override Node row(OrgUsage u, BillingCycle c) { return UsageRow.of(u, c); }
    @Override String detail(OrgUsage u, BillingCycle c) { return UsageDetail.of(u, c); }
    @Override String headline(BillingCycle c) { return "Actions quota"; }
    @Override String unusedWords() { return "with 0 used"; }

    @Override String legend() {
        return "Green: quota used · blue: month gone · big number: used over gone, above 100 runs out · Enter details · B billing page";
    }

    @Override String page(OrgUsage u) {
        return u.isPersonal() ? "https://github.com/settings/billing" : "https://github.com/organizations/" + u.org() + "/settings/billing";
    }

    @Override void fetch(Consumer<OrgUsage> row, Consumer<String> note) {
        UsageFetch.run(SettingsStore.load(), token, store, row, note);
    }
}
