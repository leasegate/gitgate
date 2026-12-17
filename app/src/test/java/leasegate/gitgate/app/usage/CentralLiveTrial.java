package leasegate.gitgate.app.usage;

import java.time.Instant;
import java.util.Optional;

import leasegate.gitgate.core.usage.*;

/// Reads the real Maven Central usage of the sign-in held by a browser profile: first through the
/// browser (cdpgate, keyed identity), then again from this process with the session that came back.
/// Prints figures and cookie NAMES only. Argument: the browser profile.
public class CentralLiveTrial {
    public static void main(String[] args) throws Exception {
        var kept = new String[]{""};
        var t0 = System.nanoTime();
        var first = CentralWeb.read(args[0], Optional.empty(), c -> kept[0] = c);
        System.out.printf("browser: %d answers in %d ms; session kept: %s%n", first.size(), ms(t0),
            String.join(", ", java.util.Arrays.stream(kept[0].split("; ")).map(p -> p.split("=", 2)[0]).toList()));
        t0 = System.nanoTime();
        var direct = CentralWeb.direct(kept[0]);
        System.out.printf("direct with the kept session: %s in %d ms%n", direct.map(m -> m.size() + " answers").orElse("REFUSED"), ms(t0));
        var bodies = direct.orElse(first);
        var c = BillingCycle.at(Instant.now());
        for (var org : CentralMetrics.orgs(bodies.get(CentralMetrics.ORGS)).orElseThrow())
            CentralMetrics.of("-", org, bodies.getOrDefault(CentralMetrics.path(org), "")).ifPresentOrElse(
                u -> System.out.printf("%-16s %-26s pace %4d%s%n", org, u.brief(), u.pace(c), u.override() ? "  own limit" : ""),
                () -> System.out.println(org + "  not read"));
        System.out.println("bad session refused: " + CentralWeb.direct("auth0AccessToken=x; appSession.0=y").isEmpty());
        if (args.length > 1 && args[1].equals("--save")) {
            // as the tray does it, with this machine's settings.toml and the session held in memory only
            var store = new CookieStore() {
                @Override public Optional<String> cookie(String account) { return Optional.of(kept[0]); }
                @Override public void keep(String account, String cookie) { kept[0] = cookie; }
            };
            CentralFetch.run(leasegate.gitgate.core.SettingsStore.load(), store, u -> {}, System.out::println);
            System.out.println("saved " + CentralCache.file());
        }
    }

    static long ms(long t0) { return (System.nanoTime() - t0) / 1_000_000; }
}
