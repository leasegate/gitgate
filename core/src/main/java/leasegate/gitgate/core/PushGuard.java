package leasegate.gitgate.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

/// Before anything is pushed under an account that names `forbidden` terms, every commit being sent
/// (see Outgoing) -- its message and its patch, for a merge what was typed while merging -- and every
/// annotated tag is searched for them. A push to a public
/// repository cannot be taken back (a force-push deletes nothing), so the time to catch a word that
/// must not be there is before it leaves. Returns the hits; an empty list means go ahead.
public final class PushGuard {

    /// `commit` is where: a commit's id, `tag <name>` or `new name`; `text` is what was found, `term` the entry of
    /// the list that found it.
    public record Hit(String commit, String text, String line, String term) {}

    static final int MAX_HITS = 20;

    /// `target` is the repository being pushed to, `org/name`, or null when its URL names none: the
    /// false matches declared for it do not count as hits. What another repository was sent with the
    /// help of its own false matches has not passed the whole list, so it is searched again here.
    public static List<Hit> scan(String git, Path repo, Account account, String target, List<String> tips) {
        if (account.getForbidden().isEmpty()) return List.of();
        var hits = new ArrayList<Hit>();
        try {
            var search = search(account, target, hits);
            Outgoing.tags(git, repo, tips, (tag, lines) -> lines.forEach(l -> search.accept(tag, l)));
            var patch = new PatchLines();
            Outgoing.log(git, repo, tips, lenientRemotes(repo, account, target), List.of("-p", "--cc", "--no-color", "--format=commit %h%n%w(0,1,1)%B"),
                line -> { if (patch.toSearch(line)) search.accept(patch.commit, line); });
        } catch (Exception e) {
            return List.of(new Hit("?", "(scan failed)", "the push guard could not search what this push sends: " + e.getMessage(), ""));
        }
        return hits;
    }

    /// The same search in the names of the branches and tags a push creates: they are published too.
    public static List<Hit> names(Account account, String target, List<String> names) {
        var hits = new ArrayList<Hit>();
        names.forEach(n -> search(account, target, hits).accept("new name", n));
        return hits;
    }

    /// Takes where a line stands and the line, and adds what it finds to `hits`.
    static BiConsumer<String, String> search(Account account, String target, List<Hit> hits) {
        var patterns = account.getForbidden().stream().map(t -> Pattern.compile(t, Pattern.CASE_INSENSITIVE)).toList();
        var allowed = account.falseMatchesIn(target);
        return (where, line) -> {
            for (var pat : patterns)
                find(pat, line, allowed).filter(x -> hits.size() < MAX_HITS)
                    .ifPresent(x -> hits.add(new Hit(where, x, line.length() > 160 ? line.substring(0, 160) + "..." : line, pat.pattern())));
        };
    }

    /// The remotes of this repository, other than the one pushed to, that have false matches of their own.
    static List<String> lenientRemotes(Path repo, Account account, String target) {
        return RepoConfig.find(repo).stream().flatMap(r -> r.remotes().entrySet().stream())
            .filter(e -> RepoConfig.repoOf(e.getValue()).filter(x -> !x.equalsIgnoreCase(target) && !account.falseMatchesIn(x).isEmpty()).isPresent())
            .map(java.util.Map.Entry::getKey).toList();
    }

    /// The first match on the line that no declared false match covers. The search goes on one
    /// character after a covered match begins, so it can hide nothing behind or inside it.
    static Optional<String> find(Pattern term, String line, List<FalseMatch> allowed) {
        var m = term.matcher(line);
        for (var from = 0; from <= line.length() && m.find(from); from = m.start() + 1) {
            var text = m.group();
            if (allowed.stream().noneMatch(f -> f.covers(term.pattern(), text))) return Optional.of(text);
        }
        return Optional.empty();
    }

    /// Files added or changed in the commits being sent whose path matches one of `forbidden`
    /// (the settings' forbiddenPaths and the account's own). Of a merge, the files it has as no parent has them.
    public static List<String> paths(String git, Path repo, List<String> forbidden, List<String> tips) {
        if (forbidden.isEmpty()) return List.of();
        var hits = new java.util.TreeSet<String>();
        try {
            var patterns = forbidden.stream().map(Pattern::compile).toList();
            Outgoing.log(git, repo, tips, List.of("--cc", "--name-only", "--diff-filter=AM", "--format="), line -> {
                var path = line.strip();
                if (!path.isEmpty() && patterns.stream().anyMatch(x -> x.matcher(path).find())) hits.add(path);
            });
        } catch (Exception e) { return List.of("(the path check failed: " + e.getMessage() + ")"); }
        return List.copyOf(hits);
    }

    private PushGuard() {}
}
