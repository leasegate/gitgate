package leasegate.gitgate.app.usage;

import java.util.Optional;

import leasegate.gitgate.core.SettingsStore;
import leasegate.gitgate.core.usage.BillingCycle;

/// Manual end-to-end check: reads everything for one account, with its token taken from the
/// environment variable PROBE_TOKEN. Argument: account id.
public class FetchProbe {
    public static void main(String[] args) {
        var c = BillingCycle.at(java.time.Instant.now());
        UsageFetch.run(SettingsStore.load(), id -> id.equalsIgnoreCase(args[0]) ? Optional.ofNullable(System.getenv("PROBE_TOKEN")) : Optional.empty(), new CookieStore() {
                String kept;
                @Override public Optional<String> cookie(String a) { return Optional.ofNullable(kept); }
                @Override public void keep(String a, String c) { kept = c; }
            },
            u -> System.out.printf("%s used=%.2f/%.2f pace=%d repoRows=%d %s%n", u.org(), u.used(), u.included(), u.pace(c), u.repos().size(), u.problem() == null ? "" : u.problem()),
            n -> { if (!n.startsWith("reading ")) System.out.println("note: " + n); });
    }
}
