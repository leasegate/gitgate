package leasegate.gitgate.core.usage;

import datapotter.datahelper.Data;

/// One repository's runner minutes of one kind (the billing API's SKU) this month.
@Data
public final class RepoMinutes extends RepoMinutes_A {
    String repo;
    String runner;
    double minutes;
    double gross;
}
