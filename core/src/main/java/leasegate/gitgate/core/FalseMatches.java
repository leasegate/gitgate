package leasegate.gitgate.core;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/// What gitgate says about the declared false matches, in `gitgate which` and when it refuses a push.
public final class FalseMatches {

    /// Every entry for the repositories these remote URLs name, also one that does not count and why.
    public static List<String> describe(Account a, Collection<String> urls) {
        var repos = urls.stream().flatMap(u -> RepoConfig.repoOf(u).stream()).distinct().toList();
        return a.getFalseMatches().stream().filter(f -> repos.stream().anyMatch(r -> r.equalsIgnoreCase(f.getRepo()))).map(f -> describe(a, f)).toList();
    }

    static String describe(Account a, FalseMatch f) {
        var defect = f.defect(a);
        return defect.isEmpty() ? "'" + f.getText() + "' is let through in pushes to " + f.getRepo() + " although " + f.getTerm() + " is forbidden -- " + f.getReason()
            : "NOT IN FORCE for " + f.getRepo() + ", '" + f.getText() + "' of " + f.getTerm() + ": " + defect;
    }

    /// The lines after the hits: what is already let through here, and how the user can declare one more.
    static List<String> refusal(Account a, String pushedTo, List<PushGuard.Hit> hits) {
        var known = a.getFalseMatches().stream().filter(f -> pushedTo != null && pushedTo.equalsIgnoreCase(f.getRepo())).map(f -> "Declared false match: " + describe(a, f));
        var hit = hits.getFirst();
        var declare = pushedTo == null || hit.term().isEmpty() ? Stream.<String>empty() : Stream.of(
            "If a hit is a false match in this repository, the user (not an agent) can declare it under account " + a.getId() + " in " + Places.settings() + ":",
            "  falseMatches = [{ repo = '" + pushedTo + "', term = '" + hit.term() + "', text = '" + hit.text() + "', reason = '...' }]");
        return Stream.of(known, Stream.of("Rewrite those commits; make a tag again, rename a branch."), declare, Stream.of("GITGATE_ALLOW_FORBIDDEN=1 switches the whole list off for one push.")).flatMap(x -> x).toList();
    }

    private FalseMatches() {}
}
