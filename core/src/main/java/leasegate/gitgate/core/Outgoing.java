package leasegate.gitgate.core;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/// What one push sends: the commits behind the refs git names on the pre-push hook's standard input
/// that are on no remote yet. Other local branches and tags stay on this machine, so no guard looks
/// at them: a fork's upstream tags or an old branch must not block a clean push.
public final class Outgoing {

    static final Pattern OBJECT = Pattern.compile("[0-9a-f]{40,64}"), NONE = Pattern.compile("0+");

    /// The objects being sent, from git's lines `<local ref> <local object> <remote ref> <remote object>`.
    /// A deleted ref sends nothing. The first field is whatever was typed (`HEAD@{1 day ago}`), spaces
    /// included, so the fields are counted from the end.
    public static List<String> tips(String refs) {
        var tips = new ArrayList<String>();
        for (var line : refs.lines().filter(l -> !l.isBlank()).toList()) {
            var f = line.strip().split(" ");
            if (f.length < 4 || !OBJECT.matcher(f[f.length - 3]).matches()) throw new IllegalArgumentException("git named a ref that cannot be read: " + line);
            if (!NONE.matcher(f[f.length - 3]).matches()) tips.add(f[f.length - 3]);
        }
        return tips;
    }

    /// The names of the branches and tags this push creates there. One the remote has already is not
    /// news to it, and deleting a bad name must stay possible.
    static List<String> newNames(String refs) {
        return refs.lines().map(l -> l.strip().split(" ")).filter(f -> f.length >= 4 && NONE.matcher(f[f.length - 1]).matches() && !NONE.matcher(f[f.length - 3]).matches())
            .map(f -> f[f.length - 2]).toList();
    }

    /// `git log` with these options over the commits being sent, line by line. Throws when git fails:
    /// a scan that did not run must never pass for a clean one. The tips go in on standard input, as
    /// a push of many tags would not fit on a Windows command line.
    static void log(String git, Path repo, List<String> tips, List<String> options, Consumer<String> each) throws Exception { log(git, repo, tips, List.of(), options, each); }

    /// The same, but a commit only these remotes have is looked at again.
    static void log(String git, Path repo, List<String> tips, List<String> lookAgain, List<String> options, Consumer<String> each) throws Exception {
        if (tips.isEmpty()) return;
        var cmd = new ArrayList<>(List.of(git, "-c", "core.quotepath=off", "log"));
        cmd.addAll(options);
        cmd.addAll(List.of("--stdin", "--not"));
        lookAgain.forEach(r -> cmd.add("--exclude=" + r + "/*"));
        cmd.add("--remotes");
        var p = new ProcessBuilder(cmd).directory(repo.toFile()).redirectErrorStream(true).start();
        try (var to = p.getOutputStream()) { to.write((String.join("\n", tips) + "\n").getBytes(StandardCharsets.US_ASCII)); }
        String line, last = "";
        try (var in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            while ((line = in.readLine()) != null) { each.accept(line); last = line; }
        }
        if (p.waitFor() != 0) throw new IllegalStateException("git log failed: " + last);
    }

    /// The annotated tags being sent, a tag of a tag included: `tag <name>` and its lines. Such a tag
    /// is an object with a message of its own, which `git log` never prints. Throws for a ref that leads
    /// to no commit (a tagged file, say): nothing here would search what it sends.
    static void tags(String git, Path repo, List<String> tips, BiConsumer<String, List<String>> each) throws Exception {
        if (tips.isEmpty()) return;
        var p = new ProcessBuilder(git, "cat-file", "--batch").directory(repo.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try (var ask = p.outputWriter(StandardCharsets.US_ASCII); var in = p.getInputStream()) {
            for (var left = new ArrayDeque<>(tips); !left.isEmpty(); ) {
                ask.write(left.remove() + "\n");
                ask.flush();
                var head = new StringBuilder();
                for (int c; (c = in.read()) != '\n'; head.append((char) c)) if (c < 0) throw new IllegalStateException("git cat-file stopped");
                var f = head.toString().split(" ");
                if (f.length != 3 || !f[1].equals("commit") && !f[1].equals("tag"))
                    throw new IllegalStateException("a ref leads to no commit (" + head + "), so what it sends cannot be searched");
                var text = new String(in.readNBytes(Integer.parseInt(f[2])), StandardCharsets.UTF_8);
                in.read();
                if (f[1].equals("commit")) continue;
                var lines = text.lines().toList();   // object <id>, type <type>, tag <name>, tagger <who>, then the message
                left.add(lines.getFirst().substring("object ".length()));
                each.accept(lines.get(2), lines);
            }
        }
    }

    private Outgoing() {}
}
