package leasegate.gitgate.app.usage;

import java.awt.image.BufferedImage;
import java.io.File;
import java.time.Instant;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;

import leasegate.gitgate.core.usage.*;

/// Draws made-up rows into a PNG without showing a window. Argument: the PNG to write.
public class UsageRowTrial {
    public static void main(String[] args) throws Exception {
        var done = new java.util.concurrent.CompletableFuture<Void>();
        Platform.startup(() -> {
            try {
                var c = BillingCycle.at(Instant.parse("2030-03-10T12:00:00Z"));
                var box = new VBox(6);
                box.setStyle("-fx-padding: 12;");
                for (var u : new OrgUsage[]{row("example-term", 7.44), row("example-lib", 3.2), row("example-tool", 1.4), new OrgUsage().org("example-guest").problem("no billing access")})
                    box.getChildren().add(UsageRow.of(u, c));
                var img = new Scene(box).snapshot(null);
                var out = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                for (var y = 0; y < out.getHeight(); y++) for (var x = 0; x < out.getWidth(); x++) out.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                ImageIO.write(out, "png", new File(args[0]));
                done.complete(null);
            } catch (Throwable e) { done.completeExceptionally(e); }
        });
        done.get();
        Platform.exit();
    }

    static OrgUsage row(String org, double used) { return new OrgUsage().org(org).used(used).included(12); }
}
