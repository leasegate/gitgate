package leasegate.gitgate.core.usage;

import java.util.Optional;
import java.util.regex.Pattern;

/// The "Compute $2.66 used / $12.00 included" line of an organisation's billing page. The billing
/// API does not give this figure.
public final class BillingText {

    static final Pattern COMPUTE = Pattern.compile("Compute\\s*\\$([\\d.,]+) used / \\$([\\d.,]+) included");

    public record Quota(double used, double included) {}

    public static Optional<Quota> parse(String pageText) {
        var m = COMPUTE.matcher(pageText == null ? "" : pageText);
        return m.find() ? Optional.of(new Quota(number(m.group(1)), number(m.group(2)))) : Optional.empty();
    }

    static double number(String s) { return Double.parseDouble(s.replace(",", "")); }

    private BillingText() {}
}
