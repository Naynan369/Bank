package com.banksim.ui;

import com.banksim.engine.SimulationEngine.Config;
import com.banksim.service.StaffingComparison;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

final class ComparisonPanel extends VBox {
    private final TableView<StaffingComparison.Result> table = new TableView<>();
    private final Label summary = new Label("Compare the active seeded scenario with 1–4 tellers per branch.");
    ComparisonPanel(Supplier<Config> configuration) {
        super(12);
        Button compare = new Button("Run staffing comparison"); compare.setId("compareButton"); compare.getStyleClass().add("primary");
        Label note = new Label("Uses identical generated customers and the active queue policy. Manual customers are excluded. Your live run stays unchanged.");
        note.setWrapText(true); note.getStyleClass().add("muted");
        summary.setWrapText(true); summary.getStyleClass().add("comparison-summary"); summary.setId("comparisonSummary");
        HBox toolbar = new HBox(compare); toolbar.setAlignment(Pos.CENTER_LEFT);
        table.setId("comparisonTable"); table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(42); table.setMinHeight(120);
        table.setPlaceholder(new Label("Run the experiment to compare staffing levels."));
        column("Tellers / branch", r -> Integer.toString(r.tellersPerBank()));
        column("Avg wait · min", r -> decimal(r.metrics().averageWait()));
        column("P95 wait · min", r -> decimal(r.metrics().p95Wait()));
        column("Within 5 min", r -> String.format(Locale.US, "%.0f%%", r.metrics().serviceLevel() * 100));
        column("Utilisation", r -> String.format(Locale.US, "%.0f%%", r.metrics().utilisation() * 100));
        column("Finish · min", r -> decimal(r.metrics().time()));
        column("Rejected", r -> Integer.toString(r.metrics().rejected()));
        compare.setOnAction(e -> {
            Config active = configuration.get();
            var results = new StaffingComparison().compare(active);
            table.getItems().setAll(results);
            double difference = results.getFirst().metrics().averageWait() - results.getLast().metrics().averageWait();
            summary.setText(active.customers() == 0 ? "No generated customers. Add a population in Scenario and apply it first."
                    : String.format(Locale.US, "Seed %d · %d customers · average wait with 4 tellers is %.2f min %s than with 1.",
                    active.seed(), active.customers(), Math.abs(difference), difference >= 0 ? "lower" : "higher"));
        });
        VBox.setVgrow(table, Priority.ALWAYS); getChildren().addAll(toolbar, note, table, summary);
    }
    void clear() { table.getItems().clear(); summary.setText("Scenario changed. Run a new staffing comparison."); }
    private void column(String name, Function<StaffingComparison.Result, String> value) {
        TableColumn<StaffingComparison.Result, String> column = new TableColumn<>(name);
        column.setCellValueFactory(v -> new ReadOnlyStringWrapper(value.apply(v.getValue())));
        column.setSortable(false); column.setPrefWidth(110); table.getColumns().add(column);
    }
    private static String decimal(double d) { return String.format(Locale.US, "%.2f", d); }
}
