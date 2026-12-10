package leasegate.gitgate.core.usage;

import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;

/// The billing page's own request for what is used of the included Actions quota:
/// `/organizations/<org>/settings/billing/discounts`, answered only to a web session.
public final class Discounts {

    static final ObjectMapper M = new ObjectMapper();

    public record Quota(double used, double included) {}

    public static String path(String org, int year, int month) {
        return "/organizations/" + org + "/settings/billing/discounts?month=" + month + "&year=" + year + "&reloadKey=0&filter_included_usage=true";
    }

    /// The same request for the signed-in user's own account, whose billing page is /settings/billing.
    public static String ownPath(int year, int month) {
        return "/settings/billing/discounts?month=" + month + "&year=" + year + "&reloadKey=0&filter_included_usage=true";
    }

    public static Optional<Quota> parse(String json) {
        try {
            for (var d : M.readTree(json).path("discounts")) {
                var included = d.path("targetAmount").asDouble();
                if (included <= 0) continue;
                for (var t : d.path("targets"))
                    if (t.path("id").asText().equals("actions_linux")) return Optional.of(new Quota(d.path("currentAmount").asDouble(), included));
            }
        } catch (Exception notJson) { return Optional.empty(); }
        return Optional.empty();
    }

    private Discounts() {}
}
