package leasegate.gitgate.core;

/// Reads the lines of `git log -p --cc --format=commit %h%n%w(0,1,1)%B` and tells which of them to search.
/// The message is indented by one space, so its own "- item" and "commit ..." lines cannot pass for the
/// patch's or git's. Of an ordinary commit every line counts but the removed ones. Of a merge only what
/// was typed while merging does: a `+` for every parent. The rest came in with a parent, and is searched
/// in that parent's own commits or is on a remote already.
final class PatchLines {

    String commit = "?";
    int parents = 1;

    boolean toSearch(String line) {
        if (line.startsWith("commit ")) { commit = line.substring(7).trim(); parents = 1; return false; }
        if (line.startsWith("diff ")) parents = 1;
        if (line.startsWith("@@@")) { parents = line.indexOf(' ') - 1; return false; }
        if (parents > 1) return line.startsWith("+".repeat(parents));
        return !line.startsWith("-") || line.startsWith("---");
    }
}
