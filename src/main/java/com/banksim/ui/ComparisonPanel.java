package com.banksim.ui;

import com.banksim.engine.SimulationEngine.Config;
import com.banksim.service.StaffingComparison;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.Locale;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

final class ComparisonPanel extends VBox {
    private static final int RUNS = 20;
    private final TableView<StaffingComparison.Summary> table = new TableView<>();
    private final Label summary = new Label("Compare 1–4 tellers per branch across 20 seeded workloads.");
    private final Button compare = new Button("Compare 20 seeded runs");
    private long revision;
    ComparisonPanel(Supplier<Config> configuration) {
        super(12);
        compare.setId("compareButton"); compare.getStyleClass().add("primary");
        Label note = new Label("Each staffing level sees the same 20 seeded workloads and queue policy. The range shows variation across seeds. Manual visits are excluded; your live run stays unchanged.");
        note.setWrapText(true); note.getStyleClass().add("muted");
        summary.setWrapText(true); summary.getStyleClass().add("comparison-summary"); summary.setId("comparisonSummary");
        HBox toolbar = new HBox(compare); toolbar.setAlignment(Pos.CENTER_LEFT);
        table.setId("comparisonTable"); table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(42); table.setMinHeight(120);
        table.setPlaceholder(new Label("Run the experiment to compare staffing levels."));
        column("Tellers / branch", r -> Integer.toString(r.tellersPerBank()));
        column("Mean wait · min", r -> decimal(r.meanWait()));
        column("Wait range · min", r -> decimal(r.minWait()) + "–" + decimal(r.maxWait()));
        column("Mean P95 · min", r -> decimal(r.meanP95Wait()));
        column("Mean utilisation", r -> String.format(Locale.US, "%.0f%%", r.meanUtilisation() * 100));
        column("Mean finish · min", r -> decimal(r.meanFinishTime()));
        column("Mean rejected", r -> decimal(r.meanRejected()));
        compare.setOnAction(e -> {
            Config active = configuration.get();
            long requestedRevision = revision;
            compare.setDisable(true);
            summary.setText("Comparing " + RUNS + " seeded workloads…");
            Task<List<StaffingComparison.Summary>> task = new Task<>() {
                @Override protected List<StaffingComparison.Summary> call() {
                    return new StaffingComparison().compareAcrossSeeds(active, RUNS);
                }
            };
            task.setOnSucceeded(done -> {
                compare.setDisable(false);
                if (requestedRevision != revision) return;
                var results = task.getValue();
                table.getItems().setAll(results);
                double difference = results.getFirst().meanWait() - results.getLast().meanWait();
                summary.setText(active.customers() == 0 ? "No generated customers. Add a population in Scenario and apply it first."
                        : String.format(Locale.US, "%d seeds starting at %d · %d visits per run · mean wait with 4 tellers is %.2f min %s than with 1.",
                        RUNS, active.seed(), active.customers(), Math.abs(difference), difference >= 0 ? "lower" : "higher"));
            });
            task.setOnFailed(failed -> {
                compare.setDisable(false);
                if (requestedRevision == revision)
                    summary.setText("Comparison could not finish: " + task.getException().getMessage());
            });
            Thread worker = new Thread(task, "staffing-comparison");
            worker.setDaemon(true);
            worker.start();
        });
        VBox.setVgrow(table, Priority.ALWAYS); getChildren().addAll(toolbar, note, table, summary);
    }
    void clear() {
        revision++;
        table.getItems().clear();
        summary.setText("Scenario changed. Run a new 20-seed staffing comparison.");
    }
    private void column(String name, Function<StaffingComparison.Summary, String> value) {
        TableColumn<StaffingComparison.Summary, String> column = new TableColumn<>(name);
        column.setCellValueFactory(v -> new ReadOnlyStringWrapper(value.apply(v.getValue())));
        column.setSortable(false); column.setPrefWidth(110); table.getColumns().add(column);
    }
    private static String decimal(double d) { return String.format(Locale.US, "%.2f", d); }
}
