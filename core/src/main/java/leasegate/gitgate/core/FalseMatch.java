package leasegate.gitgate.core;

import datapotter.datahelper.Data;

/// One false match of the push guard, declared by the user in settings.toml: in the repository `repo`
/// (`org/name`, the one being pushed to), the word `text` is not what the forbidden `term` is meant
/// for. Exact on all three, the case of `text` included: the same word elsewhere, or spelled in
/// another case, is still refused. Only the settings hold these, never a repository's own files.
@Data
public final class FalseMatch extends FalseMatch_A {
    String repo;
    /// An entry of the account's `forbidden`, as it is written there.
    String term;
    String text;
    String reason;

    /// Why this entry does not count; empty when it does.
    public String defect(Account a) {
        if (blank(repo) || blank(term) || blank(text)) return "repo, term and text must all be given";
        if (blank(reason)) return "no reason is given";
        return a.getForbidden().contains(term) ? "" : "the account's forbidden list has no such term";
    }

    /// `term` let this match through: the whole matched text, letter for letter.
    boolean covers(String term, String matched) { return this.term.equals(term) && text.equals(matched); }

    static boolean blank(String s) { return s == null || s.isBlank(); }
}
