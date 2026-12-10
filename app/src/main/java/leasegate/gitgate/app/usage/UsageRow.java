package leasegate.gitgate.app.usage;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import leasegate.gitgate.core.usage.*;

/// The widget of one organisation: used (green) over time gone (blue), the pace, macOS minutes left.
final class UsageRow {

    static final String GREEN = "#2e7d32", BLUE = "#1565c0", AMBER = "#b26a00", RED = "#c62828";

    static HBox of(OrgUsage u, BillingCycle c) {
        var name = new Label(u.isPersonal() ? u.org() + " (own)" : u.org());
        name.setMinWidth(150);
        if (!u.known()) return line(name, new Label(u.problem() == null ? "quota not read" : u.problem()));
        if (u.problem() != null) name.setText(name.getText() + (u.problem().equals("reading...") ? " …" : " *"));
        var shares = new VBox(percent(u.usedShare(), GREEN), percent(c.elapsed(), BLUE));
        shares.setMinWidth(44);
        shares.setAlignment(Pos.CENTER_RIGHT);
        var bars = new VBox(3, bar(u.usedShare(), GREEN), bar(c.elapsed(), BLUE));
        bars.setAlignment(Pos.CENTER_LEFT);
        var pace = u.pace(c);
        var number = new Label(String.valueOf(pace));
        number.setMinWidth(54);
        number.setAlignment(Pos.CENTER_RIGHT);
        number.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: " + (pace >= 100 ? RED : pace >= 80 ? AMBER : GREEN) + ";");
        var mac = new Label("mac " + u.minutesLeft(OrgUsage.MACOS) + " min");
        mac.setMinWidth(100);
        mac.setAlignment(Pos.CENTER_RIGHT);
        return line(name, shares, bars, number, mac);
    }

    static Label percent(double share, String color) {
        var l = new Label(Math.round(share * 100) + "%");
        l.setStyle("-fx-font-size: 11px; -fx-text-fill: " + color + ";");
        return l;
    }

    static StackPane bar(double share, String color) {
        var back = new Region();
        back.setStyle("-fx-background-color: #8884;");
        var fill = new Region();
        fill.setStyle("-fx-background-color: " + color + ";");
        fill.setMaxWidth(200 * Math.clamp(share, 0, 1));
        var p = new StackPane(back, fill);
        StackPane.setAlignment(fill, Pos.CENTER_LEFT);
        p.setMinSize(200, 9);
        p.setMaxSize(200, 9);
        return p;
    }

    static HBox line(javafx.scene.Node... parts) {
        var box = new HBox(8, parts);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }
}
