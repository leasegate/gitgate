package leasegate.gitgate.app.usage;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import leasegate.gitgate.core.usage.BillingCycle;
import leasegate.ui.ApprovalParts;

/// One tab of the usage window: one row per organisation, worst pace first, those with nothing used
/// folded into the heading until F4, a detail text per organisation. What was read stays while the
/// tray runs; the window opens from the saved figures and reads again on F5.
abstract class UsageTab<T> {

    final Map<String, T> rows = new LinkedHashMap<>();
    final String title;
    String note = "";
    boolean busy, showUnused;
    Instant read;
    Runnable redraw = () -> {};
    ListView<T> list;
    TextArea detail;
    T shown;

    UsageTab(String title) { this.title = title; }

    /// Fills `rows` and `read` from the saved figures.
    abstract void restore();
    abstract String key(T u);
    abstract String name(T u);
    abstract boolean known(T u);
    abstract boolean unused(T u);
    abstract long pace(T u, BillingCycle c);
    abstract Node row(T u, BillingCycle c);
    abstract String detail(T u, BillingCycle c);
    /// The heading's first words and what the folded rows are called.
    abstract String headline(BillingCycle c);
    abstract String unusedWords();
    abstract String legend();
    abstract String page(T u);
    /// Runs on a worker thread; `row` and `note` may be called from any thread.
    abstract void fetch(Consumer<T> row, Consumer<String> note) throws Exception;

    Node build() {
        if (!busy) restore();
        list = new ListView<>();
        list.setPrefHeight(420);
        // a light selection: the rows' red, green and blue figures stay readable on it
        list.setStyle("-fx-selection-bar: #d4e6f7; -fx-selection-bar-non-focused: #e6e6e6;");
        list.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(T u, boolean empty) {
                super.updateItem(u, empty);
                setText(null);
                setGraphic(empty || u == null ? null : row(u, BillingCycle.at(Instant.now())));
            }
        });
        detail = new TextArea();
        detail.setEditable(false);
        detail.setStyle("-fx-font-family: Consolas, monospace;");
        detail.setVisible(false);
        var head = new Label();
        var status = new Label(" ");
        status.setWrapText(true);
        redraw = () -> {
            var c = BillingCycle.at(Instant.now());
            var keep = list.getSelectionModel().getSelectedItem();
            var folded = rows.values().stream().filter(u -> known(u) && unused(u)).count();
            var visible = rows.values().stream().filter(u -> showUnused || !known(u) || !unused(u))
                .sorted(Comparator.comparing((T u) -> !known(u)).thenComparing(u -> -pace(u, c)).thenComparing(this::name)).toList();
            list.getItems().setAll(visible);
            list.refresh();
            if (keep != null && visible.contains(keep)) list.getSelectionModel().select(keep); else list.getSelectionModel().selectFirst();
            head.setText(headline(c) + " · " + c.daysLeft() + " days left"
                + (read == null ? "" : " · read " + DateTimeFormatter.ofPattern("d MMM HH:mm").format(read.atZone(ZoneId.systemDefault())))
                + (folded == 0 || showUnused ? "" : " · " + folded + " organisations " + unusedWords() + " (F4 shows them)"));
            status.setText(busy ? "Reading... " + note : note);
        };
        redraw.run();
        var box = new VBox(8, head, new StackPane(list, detail), status, ApprovalParts.small(legend(), "#777"));
        VBox.setVgrow(box.getChildren().get(1), Priority.ALWAYS);
        return box;
    }

    void reload() {
        if (busy) return;
        busy = true;
        note = "";
        redraw.run();
        Thread.ofPlatform().daemon().name("gitgate-usage-" + title).start(() -> {
            var problems = new LinkedHashSet<String>();
            try {
                fetch(u -> Platform.runLater(() -> { rows.put(key(u), u); redraw.run(); }),
                    n -> Platform.runLater(() -> { if (!n.startsWith("reading ")) problems.add(n); note = n; redraw.run(); }));
            } catch (Exception e) { problems.add(String.valueOf(e.getMessage())); }
            Platform.runLater(() -> { busy = false; read = Instant.now(); note = String.join("\n", problems); redraw.run(); });
        });
    }

    void open() {
        var u = list.getSelectionModel().getSelectedItem();
        if (u == null) return;
        shown = u;
        detail.setText(detail(u, BillingCycle.at(Instant.now())));
        detail.setVisible(true);
        list.setVisible(false);
        detail.requestFocus();
    }

    /// False when there was no detail open to go back from.
    boolean back() {
        if (!detail.isVisible()) return false;
        detail.setVisible(false);
        list.setVisible(true);
        list.requestFocus();
        return true;
    }

    void unusedToggle() { showUnused = !showUnused; redraw.run(); }

    void openPage() {
        var u = detail.isVisible() ? shown : list.getSelectionModel().getSelectedItem();
        if (u != null) UsageWindow.open(page(u));
    }

    void focus() { (detail.isVisible() ? detail : list).requestFocus(); }
}
