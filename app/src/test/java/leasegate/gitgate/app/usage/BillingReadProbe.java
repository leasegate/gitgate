package leasegate.gitgate.app.usage;

import leasegate.gitgate.core.usage.BillingText;

/// Manual check against the real site. Arguments: browser profile, organisation.
public class BillingReadProbe {
    public static void main(String[] args) throws Exception {
        try (var b = new Cdp(args[0])) {
            var t = b.text("https://github.com/organizations/" + args[1] + "/settings/billing", "used / $");
            System.out.println(args[1] + " " + BillingText.parse(t));
        }
    }
}
