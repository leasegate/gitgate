package leasegate.gitgate.app.usage;

import java.util.Optional;
import java.util.function.*;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;

import leasegate.frame.*;

/// "Usage": GitHub Actions and Maven Central, one tab each (F3 goes to the other). Enter shows an
/// organisation, B opens its web page, F5 reads the shown tab again, Esc goes back.
public final class UsageWindow {

    static final ActionsTab ACTIONS = new ActionsTab();
    static final CentralTab CENTRAL = new CentralTab();

    public static void show(Brand brand, Function<String, Optional<String>> token, CookieStore github, CookieStore central, boolean centralFirst) {
        ACTIONS.token = token;
        ACTIONS.store = github;
        CENTRAL.store = central;
        var frame = GateFrame.resizable(brand, "Usage").notOnTop().inTaskbar();
        var stage = frame.stage;
        UsageTab<?>[] all = {ACTIONS, CENTRAL};
        var tabs = new TabPane(new Tab(ACTIONS.title, ACTIONS.build()), new Tab(CENTRAL.title, CENTRAL.build()));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        Supplier<UsageTab<?>> current = () -> all[Math.max(0, tabs.getSelectionModel().getSelectedIndex())];
        Runnable shown = () -> {
            var t = current.get();
            t.focus();
            if (t.read == null) t.reload();
        };
        var fkeys = new FKeys().bind(KeyCode.F2, "Details", "#2e6da8", () -> current.get().open())
            .bind(KeyCode.F3, "Other tab", "#2e7d32", () -> tabs.getSelectionModel().select(1 - tabs.getSelectionModel().getSelectedIndex()))
            .bind(KeyCode.F4, "Show unused", "#5b3fa0", () -> current.get().unusedToggle())
            .bind(KeyCode.F5, "Refresh", "#555", () -> current.get().reload())
            .bind(KeyCode.F6, "Web page", "#555", () -> current.get().openPage())
            .bind(KeyCode.ESCAPE, "Back", "#777", () -> { if (!current.get().back()) stage.close(); });
        var root = new VBox(8, tabs, fkeys.bar);
        root.setPadding(new Insets(14));
        root.setPrefWidth(700);
        var scene = frame.scene(root);
        fkeys.install(scene);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && current.get().list.isFocused()) { current.get().open(); e.consume(); }
            if (e.getCode() == KeyCode.B && !e.isShortcutDown()) { current.get().openPage(); e.consume(); }
        });
        tabs.getSelectionModel().select(centralFirst ? 1 : 0);
        tabs.getSelectionModel().selectedIndexProperty().addListener((o, was, now) -> Platform.runLater(shown));
        stage.show();
        stage.toFront();
        shown.run();
    }

    /// Opens in the default browser.
    static void open(String url) {
        try { new ProcessBuilder("cmd", "/c", "start", "", url).start(); } catch (Exception e) { System.err.println("cannot open " + url); }
    }
}
