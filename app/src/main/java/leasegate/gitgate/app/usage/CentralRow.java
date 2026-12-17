package leasegate.gitgate.app.usage;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import leasegate.gitgate.core.usage.*;

import static leasegate.gitgate.app.usage.UsageRow.*;

/// The widget of one Maven Central organisation: the nearest limit used (green) over time gone
/// (blue), the pace, and releases with size or files beside it.
final class CentralRow {

    static HBox of(CentralUsage u, BillingCycle c) {
        var name = new Label(u.org());
        name.setMinWidth(150);
        if (!u.known()) return line(name, new Label(u.problem() == null ? "not read" : u.problem()));
        if (u.problem() != null) name.setText(name.getText() + " *");
        var shares = new VBox(percent(u.worstShare(), GREEN), percent(c.elapsed(), BLUE));
        shares.setMinWidth(44);
        shares.setAlignment(Pos.CENTER_RIGHT);
        var bars = new VBox(3, bar(u.worstShare(), GREEN), bar(c.elapsed(), BLUE));
        bars.setAlignment(Pos.CENTER_LEFT);
        var pace = u.pace(c);
        var number = new Label(String.valueOf(pace));
        number.setMinWidth(54);
        number.setAlignment(Pos.CENTER_RIGHT);
        number.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: " + (u.releasesLeft() == 0 || pace >= 100 ? RED : pace >= 80 ? AMBER : GREEN) + ";");
        var brief = new Label(u.brief());
        brief.setMinWidth(150);
        brief.setAlignment(Pos.CENTER_RIGHT);
        if (u.releasesLeft() == 0) brief.setStyle("-fx-text-fill: " + RED + ";");
        return line(name, shares, bars, number, brief);
    }
}
