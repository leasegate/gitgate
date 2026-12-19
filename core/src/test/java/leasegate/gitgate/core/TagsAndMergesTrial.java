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
            "alsoEmails = ['alpha@noreply.example']", "forbidden = ['" + WORD + "', '\\bMOV\\b']", "forbiddenPaths = ['(^|/)notes/']",
            "falseMatches = [{ repo = 'alpha-org/asm', term = '\\bMOV\\b', text = 'mov', reason = 'the instruction' }]", "",
            "[[account]]", "id = 'bb'", "name = 'Beta'", "userName = 'beta'", "userEmail = 'beta@example.org'", "alsoEmails = ['beta@noreply.example']", ""));
        s = SettingsStore.load(root.resolve("settings.toml"));
        tags(repo(work.resolve("tags")));
        merges(work);
        names(repo(work.resolve("names")));
        taggers(work);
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

    static void names(Path r) throws Exception {
        var c = commit(r, "clean", "clean");
        var bad = "refs/heads/" + WORD + "-fix";
        check("a new branch whose name holds a term: refused", refs(r, OTHER, "refs/heads/main " + c + " " + bad + " " + NOTHING) == 1 && said.contains("new name  [" + WORD + "]  " + bad));
        check("...a lightweight tag too", refs(r, OTHER, "refs/tags/x " + c + " refs/tags/" + WORD + " " + NOTHING) == 1);
        check("...but not for the local name, which is not sent", refs(r, OTHER, bad + " " + c + " refs/heads/fine " + NOTHING) == 0);
        check("a branch the remote has under such a name can be updated, and deleted", refs(r, OTHER, bad + " " + c + " " + bad + " " + c) == 0 && refs(r, OTHER, "(delete) " + NOTHING + " " + bad + " " + c) == 0);
        check("a declared false match holds for a name, in its repository only", refs(r, ASM, "x " + c + " refs/heads/mov " + NOTHING) == 0 && refs(r, OTHER, "x " + c + " refs/heads/mov " + NOTHING) == 1);
    }

    static void taggers(Path work) throws Exception {
        var r = repo(work.resolve("taggers"));
        commit(r, "clean", "clean");
        for (var who : List.of("alpha@example.org", "alpha@noreply.example", "someone@upstream.example", "beta@example.org", "Beta@NoReply.example"))
            g(r, "-c", "user.name=x", "-c", "user.email=" + who, "tag", "-a", who.replace('@', '-'), "-m", "clean\n\ntagger beta <beta@example.org> in the message only");
        check("tags of the account itself, by each of its addresses, go", tag(r, "alpha-example.org") == 0 && tag(r, "alpha-noreply.example") == 0);
        check("a tag of somebody upstream goes", tag(r, "someone-upstream.example") == 0);
        check("a tag made as the user's other account: refused, and named", tag(r, "beta-example.org") == 1 && said.contains("tag beta-example.org  by x <beta@example.org>"));
        check("...by its other address too, in any case", tag(r, "Beta-NoReply.example") == 1);
        var hidden = repo(work.resolve("anonymous"));
        g(hidden, "config", "gitgate.account", "aa");
        g(hidden, "config", "gitgate.identity", "anonymous");
        Files.writeString(hidden.resolve("f.txt"), "x");
        g(hidden, "add", ".");
        g(hidden, "-c", "user.name=User", "-c", "user.email=user@example.com", "-c", "core.hooksPath=", "commit", "-q", "-m", "x");
        me(hidden, "tag", "-a", "own", "-m", "x");
        check("in an anonymous repository the account's own name on a tag: refused", tag(hidden, "own") == 1 && said.contains("tag own  by alpha"));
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
