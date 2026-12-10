package leasegate.gitgate.app.usage;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;

import leasegate.frame.*;
import leasegate.gitgate.core.*;
import leasegate.gitgate.core.usage.*;
import leasegate.ui.ApprovalParts;

/// "Actions usage": one row per organisation, worst pace first, those with nothing used folded into
/// one line (F4). Enter shows an organisation, B opens its billing page, F5 reads again, Esc goes
/// back. What was read stays while the tray runs.
public final class UsageWindow {

    static final Map<String, OrgUsage> ROWS = new LinkedHashMap<>();
    static String note = "";
    static boolean busy, showUnused;
    static Instant read;
    static Runnable redraw = () -> {};

    public static void show(Brand brand, Function<String, Optional<String>> token, CookieStore store) {
        if (!busy) {
            var saved = UsageCache.load();
            saved.rows().forEach(u -> ROWS.put(u.account() + "/" + u.org(), u));
            if (saved.read() != null) read = saved.read();
        }
        var frame = GateFrame.resizable(brand, "Actions usage").notOnTop().inTaskbar();
        var stage = frame.stage;
        var list = new ListView<OrgUsage>();
        list.setPrefHeight(420);
        list.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(OrgUsage u, boolean empty) {
                super.updateItem(u, empty);
                setText(null);
                setGraphic(empty || u == null ? null : UsageRow.of(u, BillingCycle.at(Instant.now())));
            }
        });
        var detail = new TextArea();
        detail.setEditable(false);
        detail.setStyle("-fx-font-family: Consolas, monospace;");
        detail.setVisible(false);
        var head = new Label();
        var status = new Label(" ");
        status.setWrapText(true);
        var shown = new OrgUsage[1];

        redraw = () -> {
            var c = BillingCycle.at(Instant.now());
            var keep = list.getSelectionModel().getSelectedItem();
            var unused = ROWS.values().stream().filter(u -> u.known() && u.used() == 0).count();
            var rows = ROWS.values().stream().filter(u -> showUnused || !u.known() || u.used() > 0)
                .sorted(Comparator.comparing((OrgUsage u) -> !u.known()).thenComparing(u -> -u.pace(c)).thenComparing(u -> u.org())).toList();
            list.getItems().setAll(rows);
            list.refresh();
            if (keep != null && rows.contains(keep)) list.getSelectionModel().select(keep); else list.getSelectionModel().selectFirst();
            head.setText("Actions quota · " + c.daysLeft() + " days left"
                + (read == null ? "" : " · read " + DateTimeFormatter.ofPattern("d MMM HH:mm").format(read.atZone(ZoneId.systemDefault())))
                + (unused == 0 || showUnused ? "" : " · " + unused + " organisations with 0 used (F4 shows them)"));
            status.setText(busy ? "Reading... " + note : note);
        };
        Runnable reload = () -> {
            if (busy) return;
            busy = true;
            note = "";
            redraw.run();
            Thread.ofPlatform().daemon().name("gitgate-usage").start(() -> {
                var problems = new LinkedHashSet<String>();
                try {
                    UsageFetch.run(SettingsStore.load(), token, store,
                        u -> Platform.runLater(() -> {
                            var key = u.account() + "/" + u.org();
                            ROWS.put(key, u);
                            redraw.run();
                        }),
                        n -> Platform.runLater(() -> { if (!n.startsWith("reading ")) problems.add(n); note = n; redraw.run(); }));
                } catch (Exception e) { problems.add(String.valueOf(e.getMessage())); }
                Platform.runLater(() -> { busy = false; read = Instant.now(); note = String.join("\n", problems); redraw.run(); });
            });
        };
        Runnable open = () -> {
            var u = list.getSelectionModel().getSelectedItem();
            if (u == null) return;
            shown[0] = u;
            detail.setText(UsageDetail.of(u, BillingCycle.at(Instant.now())));
            detail.setVisible(true);
            list.setVisible(false);
            detail.requestFocus();
        };
        Runnable back = () -> {
            if (!detail.isVisible()) { stage.close(); return; }
            detail.setVisible(false);
            list.setVisible(true);
            list.requestFocus();
        };
        Runnable billing = () -> {
            var u = detail.isVisible() ? shown[0] : list.getSelectionModel().getSelectedItem();
            if (u != null) open(u.isPersonal() ? "https://github.com/settings/billing" : "https://github.com/organizations/" + u.org() + "/settings/billing");
        };
        var fkeys = new FKeys().bind(KeyCode.F2, "Details", "#2e6da8", open)
            .bind(KeyCode.F4, "Show unused", "#5b3fa0", () -> { showUnused = !showUnused; redraw.run(); })
            .bind(KeyCode.F5, "Refresh", "#555", reload)
            .bind(KeyCode.F6, "Billing page", "#555", billing)
            .bind(KeyCode.ESCAPE, "Back", "#777", back);
        var root = new VBox(8, head, new StackPane(list, detail), status, fkeys.bar,
            ApprovalParts.small("Green: quota used · blue: month gone · big number: used over gone, above 100 runs out · Enter details · B billing page", "#777"));
        root.setPadding(new Insets(14));
        root.setPrefWidth(660);
        var scene = frame.scene(root);
        fkeys.install(scene);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && list.isFocused()) { open.run(); e.consume(); }
            if (e.getCode() == KeyCode.B && !e.isShortcutDown()) { billing.run(); e.consume(); }
        });
        redraw.run();
        stage.show();
        list.requestFocus();
        if (read == null) reload.run();
    }

    /// Opens in the default browser.
    static void open(String url) {
        try { new ProcessBuilder("cmd", "/c", "start", "", url).start(); } catch (Exception e) { System.err.println("cannot open " + url); }
    }
}
