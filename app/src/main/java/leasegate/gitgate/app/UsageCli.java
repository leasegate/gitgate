package leasegate.gitgate.app;

import java.time.Instant;
import java.util.*;
import java.util.function.Predicate;

import com.fasterxml.jackson.databind.ObjectMapper;

import leasegate.gitgate.app.usage.*;
import leasegate.gitgate.core.Places;
import leasegate.gitgate.core.usage.BillingCycle;
import leasegate.transport.LeaseDeniedException;
import leasegate.transport.Links;

/// `gitgate usage`: the saved figures of GitHub Actions and Maven Central, as text or as one JSON
/// object. Exit 0 printed; 1 nothing saved, or no organisation of that name; 2 bad arguments.
final class UsageCli {

    static final String HELP = "gitgate usage [--actions|--central] [--org <name>] [--refresh] [--json] [--show]";

    static int run(List<String> args) {
        var central = !args.contains("--actions");
        var actions = !args.contains("--central");
        var at = args.indexOf("--org");
        if (at >= 0 && at + 1 >= args.size()) { System.err.println("usage: " + HELP); return 2; }
        var name = at >= 0 ? args.get(at + 1) : null;
        Predicate<String> org = o -> name == null || o.equalsIgnoreCase(name);
        if (args.contains("--show")) return show(central && !actions ? "central" : "actions");
        var notes = new LinkedHashSet<String>();
        var refreshed = true;
        if (actions && args.contains("--refresh")) refreshed &= ask("usage", notes);
        if (central && args.contains("--refresh")) refreshed &= ask("central", notes);
        var c = BillingCycle.at(Instant.now());
        var a = filtered(UsageCache.load(), org);
        var m = filtered(CentralCache.load(), org);
        var found = (actions && !a.rows().isEmpty()) || (central && !m.rows().isEmpty());
        if (args.contains("--json")) {
            var root = new ObjectMapper().createObjectNode();
            root.set("month", UsageJson.month(c));
            if (actions) root.set("actions", UsageJson.actions(a, org, c));
            if (central) root.set("central", UsageJson.central(m, org, c));
            if (args.contains("--refresh")) root.put("refreshed", refreshed);
            notes.forEach(root.withArray("notes")::add);
            System.out.println(root.toPrettyString());
        } else {
            notes.forEach(System.err::println);
            if (actions) System.out.print(UsageText.table(a));
            if (actions && central) System.out.println();
            if (central) System.out.print(UsageText.central(m));
        }
        if (name != null && !found) { System.err.println("gitgate: no organisation " + name + " in the saved figures"); return 1; }
        return a.read() == null && m.read() == null ? 1 : 0;
    }

    static UsageCache.Saved filtered(UsageCache.Saved s, Predicate<String> org) { return new UsageCache.Saved(s.read(), s.rows().stream().filter(u -> org.test(u.org())).toList()); }

    static CentralCache.Saved filtered(CentralCache.Saved s, Predicate<String> org) { return new CentralCache.Saved(s.read(), s.rows().stream().filter(u -> org.test(u.org())).toList()); }

    /// Has the running tray read again; false, with a note, when it could not.
    static boolean ask(String op, Collection<String> notes) {
        try (var io = Links.open(Places.PRODUCT, Places.runDir(), Places.PIPE)) {
            io.writeFrame("{\"gate\":{\"v\":2,\"op\":\"" + op + "\"}}");
            io.readFrame();
            return true;
        } catch (LeaseDeniedException e) { notes.add("gitgate is not running, so these are the saved figures"); }
        catch (Exception e) { notes.add("gitgate: " + e.getMessage()); }
        return false;
    }

    /// Has the running tray open the usage window on that tab, with the keyboard.
    static int show(String tab) {
        Foreground.allowAny();
        try (var io = Links.open(Places.PRODUCT, Places.runDir(), Places.PIPE)) {
            io.writeFrame("{\"gate\":{\"v\":2,\"op\":\"show\",\"tab\":\"" + tab + "\"}}");
            io.readFrame();
            return 0;
        } catch (LeaseDeniedException e) { System.err.println("gitgate is not running"); return 1; }
        catch (Exception e) { System.err.println("gitgate: " + e.getMessage()); return 1; }
    }

    private UsageCli() {}
}
