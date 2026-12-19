package leasegate.gitgate.core;

import static leasegate.gitgate.core.PushGuardTrial.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/// Proof that the push guard searches what `git log -p` alone never prints: the message of an annotated
/// tag, and what was typed while merging -- and that a merge is not refused for lines a parent brought.
/// Same scratch rules as PushGuardTrial.
/// java -cp <classes> leasegate.gitgate.core.TagsAndMergesTrial <real git.exe> <scratch dir>
public class TagsAndMergesTrial {

    static final String WORD = "internal-codename";

    public static void main(String[] args) throws Exception {
        git = args[0];
        var root = Path.of(args[1]).toRealPath();
        System.setProperty("gitgate.home", root.resolve("gghome").toString());
        var work = Files.createDirectories(root.resolve("work"));
        Files.writeString(root.resolve("settings.toml"), String.join("\n",
            "[binaries]", "git = '" + git + "'", "",
            "[[account]]", "id = 'aa'", "name = 'Alpha'", "userName = 'alpha'", "userEmail = 'alpha@example.org'", "orgs = ['alpha-org']", "paths = ['" + work + "']",
            "forbidden = ['" + WORD + "', '\\bMOV\\b']", "forbiddenPaths = ['(^|/)notes/']",
            "falseMatches = [{ repo = 'alpha-org/asm', term = '\\bMOV\\b', text = 'mov', reason = 'the instruction' }]", ""));
        s = SettingsStore.load(root.resolve("settings.toml"));
        tags(repo(work.resolve("tags")));
        merges(work);
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }

    static void tags(Path r) throws Exception {
        var c = commit(r, "clean", "clean");
        me(r, "tag", "-a", "v1", "-m", "release one\n\n- the first");
        check("a clean annotated tag goes", tag(r, "v1") == 0);
        g(r, "tag", "light");
        check("a lightweight tag goes", tag(r, "light") == 0);
        me(r, "tag", "-a", "v2", "-m", "release two\n\n- renamed from " + WORD);
        check("a term in an annotated tag's message: refused, and the tag is named", tag(r, "v2") == 1 && said.contains("tag v2  [" + WORD + "]"));
        me(r, "tag", "-a", "outer", "-m", "clean outside", "v2");
        check("...also in a tag the pushed tag points at", tag(r, "outer") == 1 && said.contains("tag v2"));
        check("...also when the commit is on a remote already", remote(r, c) && tag(r, "v2") == 1);
        check("several tags at once, one of them bad: refused", refs(r, OTHER, line(r, "v1") + "\n" + line(r, "light") + "\n" + line(r, "v2")) == 1);
        me(r, "tag", "-a", "v3", "-m", "adds mov");
        check("a declared false match holds for a tag too, in its repository only", refs(r, ASM, line(r, "v3")) == 0 && tag(r, "v3") == 1);
        g(r, "tag", "file", out(r, "rev-parse", "HEAD^{tree}"));
        check("a tag on something that is no commit: refused, not passed over", tag(r, "file") == 1 && said.contains("leads to no commit"));
        check("hundreds of refs in one push do not block", refs(r, OTHER, (line(r, "v1") + "\n").repeat(400)) == 0);
    }

    static void merges(Path work) throws Exception {
        var clean = conflict(work.resolve("m1"), "up", "mine");
        check("a merge with nothing forbidden typed in it goes", push(clean, OTHER, merge(clean, "both", null)) == 0);

        var typed = conflict(work.resolve("m2"), "up", "mine");
        var tip = merge(typed, "both " + WORD, null);
        check("a term typed while resolving a conflict: refused, and the merge is named", push(typed, OTHER, tip) == 1 && said.contains(tip.substring(0, 7) + "  [" + WORD + "]"));

        var file = conflict(work.resolve("m3"), "up", "mine");
        check("a term in a file added by the merge itself: refused", push(file, OTHER, merge(file, "both", "extra.txt")) == 1);
        var path = conflict(work.resolve("m4"), "up", "mine");
        check("a never-pushed file added by the merge itself: refused", push(path, OTHER, merge(path, "both", "notes/plan.txt")) == 1 && said.contains("notes/plan.txt"));

        var theirs = conflict(work.resolve("m5"), "up " + WORD, "mine");
        g(theirs, "update-ref", "refs/remotes/upstream/main", "up");
        check("a line the other side brought, on a remote already: the merge goes", push(theirs, OTHER, merge(theirs, "up " + WORD + "\nmine", null)) == 0);
        var sent = conflict(work.resolve("m6"), "up " + WORD, "mine");
        check("...and is refused when that side is being sent too", push(sent, OTHER, merge(sent, "up " + WORD + "\nmine", null)) == 1);

        var three = repo(work.resolve("m7"));
        commit(three, "base", "base");
        for (var b : List.of("a", "b", "c")) {
            g(three, "checkout", "-q", "-b", b, "main");
            commit(three, b, b);
        }
        me(three, "merge", "-q", "--no-commit", "a", "b");
        Files.writeString(three.resolve("extra.txt"), WORD + "\n");
        g(three, "add", ".");
        me(three, "commit", "-q", "-m", "three at once");
        check("a merge of three: refused for what was typed in it", out(three, "rev-list", "--parents", "-1", "HEAD").split(" ").length == 4 && push(three, OTHER, head(three)) == 1);
    }

    /// A repository on main whose f.txt conflicts with branch `up`.
    static Path conflict(Path dir, String up, String mine) throws Exception {
        var r = repo(dir);
        write(r, "f.txt", "one\nbase\ntwo\n");
        g(r, "checkout", "-q", "-b", "up");
        write(r, "f.txt", "one\n" + up + "\ntwo\n");
        g(r, "checkout", "-q", "main");
        write(r, "f.txt", "one\n" + mine + "\ntwo\n");
        return r;
    }

    /// Merges `up`, settling the conflict with `text`, and adding `extra` (which holds the word) if named.
    static String merge(Path r, String text, String extra) throws Exception {
        try { me(r, "merge", "-q", "up"); throw new AssertionError("no conflict"); } catch (IllegalStateException expected) {}
        Files.writeString(r.resolve("f.txt"), "one\n" + text + "\ntwo\n");
        if (extra != null) {
            Files.createDirectories(r.resolve(extra).getParent());
            Files.writeString(r.resolve(extra), (extra.startsWith("notes") ? "plans" : WORD) + "\n");
        }
        g(r, "add", ".");
        me(r, "commit", "-q", "-m", "merged");
        return head(r);
    }

    static void write(Path r, String file, String text) throws Exception {
        Files.writeString(r.resolve(file), text);
        g(r, "add", ".");
        me(r, "commit", "-q", "-m", "change");
    }

    static void me(Path r, String... args) throws Exception {
        var cmd = new java.util.ArrayList<>(List.of("-c", "user.name=alpha", "-c", "user.email=alpha@example.org", "-c", "core.hooksPath="));
        cmd.addAll(List.of(args));
        g(r, cmd.toArray(String[]::new));
    }

    static boolean remote(Path r, String commit) throws Exception { g(r, "update-ref", "refs/remotes/origin/main", commit); return true; }

    static int tag(Path r, String name) throws Exception { return refs(r, OTHER, line(r, name)); }

    static String line(Path r, String tag) throws Exception { return "refs/tags/" + tag + " " + out(r, "rev-parse", "refs/tags/" + tag) + " refs/tags/" + tag + " " + NOTHING; }
}
