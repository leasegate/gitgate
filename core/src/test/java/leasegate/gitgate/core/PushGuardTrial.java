package leasegate.gitgate.core;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// Proof for the push guard: how the forbidden terms are matched, what a declared false match lets
/// through and what it does not, and that only the commits a push sends are looked at. Real git, real
/// repositories in a scratch folder, nothing pushed; gitgate.home is a scratch folder too.
/// java -cp <classes> leasegate.gitgate.core.PushGuardTrial <real git.exe> <scratch dir>
public class PushGuardTrial {

    static final String ASM = "git@github.com:alpha-org/asm.git", OTHER = "git@github.com:alpha-org/other.git", NOTHING = "0".repeat(40);
    static int failed;
    static String git, said;
    static Settings s;

    public static void main(String[] args) throws Exception {
        git = args[0];
        var root = Path.of(args[1]).toRealPath();
        System.setProperty("gitgate.home", root.resolve("gghome").toString());
        var work = Files.createDirectories(root.resolve("work"));
        var toml = root.resolve("settings.toml");
        Files.writeString(toml, String.join("\n",
            "[binaries]", "git = '" + git + "'", "",
            "[[account]]", "id = 'aa'", "name = 'Alpha'", "userName = 'alpha'", "userEmail = 'alpha@example.org'", "orgs = ['alpha-org']", "paths = ['" + work + "']",
            "forbidden = ['internal-codename', '\\bMOV\\b', '(?-i:\\bROL\\b)']",
            "falseMatches = [{ repo = 'alpha-org/asm', term = '\\bMOV\\b', text = 'mov', reason = 'the instruction' },",
            "    { repo = 'alpha-org/asm', term = 'internal-codename', text = 'internal-codename' },",
            "    { repo = 'alpha-org/asm', term = 'codename', text = 'internal-codename', reason = 'not a term of the list' }]", ""));
        s = SettingsStore.load(toml);

        terms(work);
        falseMatches(work);
        onlyWhatIsSent(work);
        repoNames();
        System.out.println(failed == 0 ? "ALL PASSED" : failed + " FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }

    static void terms(Path work) throws Exception {
        var r = repo(work.resolve("terms"));
        check("a term matches in any case: lower", push(r, OTHER, commit(r, "mov eax", "a")) == 1 && said.contains("[mov]"));
        var r2 = repo(work.resolve("t2"));
        check("...and upper", push(r2, OTHER, commit(r2, "MOV eax", "a")) == 1 && said.contains("[MOV]"));
        var r3 = repo(work.resolve("t3"));
        check("a term can say itself that case counts, (?-i:...): the other case passes", push(r3, OTHER, commit(r3, "rol eax", "a")) == 0);
        check("...and the spelled case is refused", push(r3, OTHER, commit(r3, "ROL eax", "b")) == 1 && said.contains("[ROL]"));
        var r4 = repo(work.resolve("t4"));
        check("a term in a list item of the commit message is found", push(r4, OTHER, commit(r4, "clean", "subject\n\n- internal-codename is done")) == 1);
        var r5 = repo(work.resolve("t5"));
        check("...and in a message line that looks like git's own commit line", push(r5, OTHER, commit(r5, "clean", "subject\n\ncommit internal-codename")) == 1);
    }

    static void falseMatches(Path work) throws Exception {
        var r = repo(work.resolve("asm"));
        var first = commit(r, "emit mov(a, b); mov mov", "[mov] shift");
        check("a declared false match passes in its repository, in the file and the message", push(r, ASM, first) == 0);
        check("...by any of git's URL forms", push(r, "https://github.com/Alpha-Org/asm", first) == 0);
        check("...and is refused in another repository of the account", push(r, OTHER, first) == 1 && said.contains("[mov]"));
        check("...where the refusal gives the line the user can add", said.contains("falseMatches = [{ repo = 'alpha-org/other', term = '\\bMOV\\b', text = 'mov', reason = '...' }]"));
        check("...and on another host that only looks like it", push(r, "https://example.org/github.com/alpha-org/asm.git", first) == 1);

        var n = 0;
        g(r, "remote", "add", "asm", ASM);
        g(r, "update-ref", "refs/remotes/asm/topic/main", first);
        check("once pushed there, it is still refused in another repository", push(r, OTHER, first) == 1 && said.contains("[mov]"));
        check("...and still passes in its own", push(r, ASM, commit(r, "mov again", "more")) == 0);
        g(r, "remote", "add", "up", "git@github.com:alpha-org/up.git");
        g(r, "update-ref", "refs/remotes/up/main", first);
        check("...but not looked at again when a remote without false matches has it too", push(r, OTHER, first) == 0);

        for (var line : List.of("MOV", "Mov", "mov mov MOV", "MOV mov", "mov internal-codename", "Internal-Codename")) {
            var c = repo(work.resolve("asm" + n++));
            check("still refused in that repository: " + line, push(c, ASM, commit(c, line, "x")) == 1);
        }
        check("the refusal names the declared false match and its reason", said.contains("'mov' is let through in pushes to alpha-org/asm") && said.contains("the instruction"));
        check("an entry without a reason does not count, and it is said", said.contains("NOT IN FORCE") && said.contains("no reason is given"));
        check("...nor one for a term the list does not have", said.contains("no such term"));
        var which = FalseMatches.describe(s.byId("aa").orElseThrow(), List.of(ASM));
        check("gitgate which: every entry of this repository, none elsewhere", which.size() == 3 && FalseMatches.describe(s.byId("aa").orElseThrow(), List.of(OTHER)).isEmpty());
    }

    static void onlyWhatIsSent(Path work) throws Exception {
        var r = repo(work.resolve("fork"));
        var base = commit(r, "base", "base");
        g(r, "checkout", "-q", "-b", "old");
        Files.writeString(r.resolve("old.txt"), "internal-codename");
        g(r, "add", ".");
        g(r, "-c", "user.name=up", "-c", "user.email=up@stream.example", "-c", "core.hooksPath=", "commit", "-q", "-m", "upstream");
        var foreign = head(r);
        g(r, "tag", "v1");
        g(r, "-c", "user.name=alpha", "-c", "user.email=alpha@example.org", "tag", "-a", "v2", "-m", "two");
        var annotated = out(r, "rev-parse", "v2");
        g(r, "checkout", "-q", "main");
        var mine = commit(r, "mine", "mine");
        check("a clean branch goes, whatever other branches and tags hold", push(r, OTHER, mine) == 0);
        check("the other branch itself: refused", push(r, OTHER, foreign) == 1 && said.contains("another identity"));
        check("a pushed annotated tag: refused", refs(r, OTHER, "refs/tags/v2 " + annotated + " refs/tags/v2 " + NOTHING) == 1 && said.contains("another identity"));
        check("one bad ref among good ones: refused", refs(r, OTHER, "refs/heads/main " + mine + " refs/heads/main " + base + "\nrefs/tags/v1 " + foreign + " refs/tags/v1 " + NOTHING) == 1);
        check("a deletion, or nothing to send: goes", refs(r, OTHER, "(delete) " + NOTHING + " refs/heads/old " + foreign) == 0 && refs(r, OTHER, "\n") == 0);
        check("a ref typed with spaces is read", refs(r, OTHER, "old@{1 day ago} " + foreign + " refs/heads/x " + NOTHING) == 1 && said.contains("another identity"));
        check("a line that cannot be read: refused", refs(r, OTHER, "refs/heads/main") == 1);
        check("a commit git cannot read is not taken for a clean one", refs(r, OTHER, "x " + "d".repeat(40) + " refs/heads/x " + NOTHING) == 1);
        check("...by the term scan and the path scan either", !PushGuard.scan(git, r, s.byId("aa").orElseThrow(), null, List.of("d".repeat(40))).isEmpty() && !PushGuard.paths(git, r, List.of("x"), List.of("d".repeat(40))).isEmpty());
        g(r, "update-ref", "refs/remotes/origin/old", foreign);
        check("commits a remote already has are not looked at again", push(r, OTHER, foreign) == 0);
    }

    static void repoNames() {
        for (var url : List.of("git@github.com:o/r.git", "git@github.com:o/r", "https://github.com/o/r.git", "https://user@github.com/o/r/", "ssh://git@github.com/o/r.git", "git@github.com-work:o/r.git"))
            check("repoOf " + url, RepoConfig.repoOf(url).orElse("").equals("o/r"));
        for (var url : List.of("git@gitlab.com:o/r.git", "git@github.com.example.org:o/r.git", "https://example.org/github.com/o/r", "git@example.org:github.com/o/r.git", "https://github.com/o/r/x", "C:/code/github.com/o/r", ""))
            check("repoOf, none: " + url, RepoConfig.repoOf(url).isEmpty());
    }

    static int push(Path repo, String url, String tip) { return refs(repo, url, "refs/heads/main " + tip + " refs/heads/main " + NOTHING); }

    static int refs(Path repo, String url, String refs) {
        var err = new ByteArrayOutputStream();
        var code = Hooks.prePush(s, repo, url, refs + "\n", a -> { throw new AssertionError("must not ask"); }, new PrintStream(err, true));
        said = err.toString();
        return code;
    }

    static Path repo(Path dir) throws Exception {
        Files.createDirectories(dir);
        g(dir, "init", "-q", "--initial-branch=main");
        return dir;
    }

    static String commit(Path repo, String content, String msg) throws Exception {
        Files.writeString(repo.resolve("f" + System.nanoTime() + ".txt"), content + "\n");
        g(repo, "add", ".");
        g(repo, "-c", "user.name=alpha", "-c", "user.email=alpha@example.org", "-c", "core.hooksPath=", "commit", "-q", "-m", msg);
        return head(repo);
    }

    static String head(Path repo) throws Exception { return out(repo, "rev-parse", "HEAD"); }

    static void g(Path dir, String... args) throws Exception { out(dir, args); }

    static String out(Path dir, String... args) throws Exception {
        var cmd = new ArrayList<>(List.of(git));
        cmd.addAll(List.of(args));
        var p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
        var out = new String(p.getInputStream().readAllBytes()).trim();
        if (p.waitFor() != 0) throw new IllegalStateException("git " + String.join(" ", args) + ": " + out);
        return out;
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) { failed++; if (said != null) System.out.println("       said: " + said); }
    }
}
