package leasegate.gitgate.app.usage;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;

import leasegate.frame.FKeys;
import leasegate.gitgate.core.usage.*;

/// Draws the usage window's Maven Central tab into a PNG without showing a window: made-up rows,
/// or with `--saved` the figures last saved on this machine (`--saved --actions`: the Actions tab). Arguments: the PNG, then the flags.
public class UsageWindowTrial {
    public static void main(String[] args) throws Exception {
        var done = new java.util.concurrent.CompletableFuture<Void>();
        Platform.startup(() -> {
            try {
                var tab = new CentralTab() { @Override void restore() { if (args.length > 1) super.restore(); else invented().forEach(u -> rows.put(key(u), u)); } };
                var actions = List.of(args).contains("--actions");
                var tabs = new TabPane(new Tab("Actions", actions ? new ActionsTab().build() : new Label()), new Tab(tab.title, actions ? new Label() : tab.build()));
                tabs.getSelectionModel().select(actions ? 0 : 1);
                var keys = new FKeys().bind(KeyCode.F2, "Details", "#2e6da8", () -> {}).bind(KeyCode.F3, "Other tab", "#2e7d32", () -> {})
                    .bind(KeyCode.F4, "Show unused", "#5b3fa0", () -> {}).bind(KeyCode.F5, "Refresh", "#555", () -> {})
                    .bind(KeyCode.F6, "Web page", "#555", () -> {}).bind(KeyCode.ESCAPE, "Back", "#777", () -> {});
                var root = new VBox(8, tabs, keys.bar);
                root.setStyle("-fx-padding: 14; -fx-background-color: white;");
                root.setPrefSize(700, 560);
                var img = new Scene(root).snapshot(null);
                var out = new BufferedImage((int) img.getWidth(), (int) img.getHeight(), BufferedImage.TYPE_INT_ARGB);
                for (var y = 0; y < out.getHeight(); y++) for (var x = 0; x < out.getWidth(); x++) out.setRGB(x, y, img.getPixelReader().getArgb(x, y));
                ImageIO.write(out, "png", new File(args[0]));
                if (!tab.rows.isEmpty()) System.out.println(CentralDetail.of(tab.rows.values().iterator().next(), BillingCycle.at(java.time.Instant.now())));
                done.complete(null);
            } catch (Throwable e) { done.completeExceptionally(e); }
        });
        done.get();
        Platform.exit();
    }

    static List<CentralUsage> invented() {
        return List.of(row("example-run", 7, 108, 796).override(true).granted("2030-01-12T06:00:00Z"), row("example-lib", 4, 2, 96), row("example-gate", 3, 7, 522),
            row("example-ml", 2, 33, 112), row("example-idle", 0, 0, 0), new CentralUsage().account("a").org("example-gone").problem("not read"));
    }

    static CentralUsage row(String org, long releases, long mb, long files) {
        return new CentralUsage().account("a").org(org).releases(releases).size(mb * CentralUsage.MB).files(files)
            .limitReleases(7).limitSize(org.equals("example-run") ? 150 * CentralUsage.MB : 80 * CentralUsage.MB).limitFiles(1000).namespaces(List.of("io.github." + org));
    }
}
