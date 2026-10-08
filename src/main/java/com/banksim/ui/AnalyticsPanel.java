package com.banksim.ui;

import com.banksim.engine.SimulationEngine;
import javafx.geometry.Pos;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.*;
import java.util.Locale;

/** A view of immutable engine snapshots; computes no simulation rules. */
final class AnalyticsPanel extends VBox {
    private final Label p95 = value(), service = value(), peak = value(), throughput = value();
    private final LineChart<Number, Number> queue;
    private final FlowPane branches = new FlowPane(16, 12);
    AnalyticsPanel() {
        super(12);
        NumberAxis time = new NumberAxis(), count = new NumberAxis();
        time.setLabel("Simulated minutes"); count.setLabel("Waiting customers"); count.setMinorTickVisible(false);
        queue = new LineChart<>(time, count);
        queue.setId("queueChart"); queue.setAnimated(false); queue.setCreateSymbols(false); queue.setLegendVisible(false);
        queue.setMinHeight(120); queue.setPrefHeight(190); VBox.setVgrow(queue, Priority.ALWAYS);
        FlowPane stats = new FlowPane(28, 12, metric("95TH PERCENTILE WAIT", p95), metric("STARTED WITHIN 5 MIN", service),
                metric("PEAK NETWORK QUEUE", peak), metric("SERVED PER HOUR", throughput));
        Label note = new Label("Wait metrics include customers whose service has started. Branch utilisation is time-weighted.");
        note.getStyleClass().add("muted"); note.setWrapText(true);
        getChildren().addAll(stats, queue, branches, note);
    }
    void refresh(SimulationEngine engine) {
        var m = engine.metrics();
        p95.setText(String.format(Locale.US, "%.2f min", m.p95Wait()));
        boolean started = engine.customers().stream().anyMatch(c -> c.started() >= 0);
        service.setText(started ? String.format(Locale.US, "%.0f%%", m.serviceLevel() * 100) : "—");
        peak.setText(Integer.toString(m.peakQueue())); throughput.setText(String.format(Locale.US, "%.1f", m.throughputPerHour()));
        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        int previous = 0;
        for (var point : engine.history()) {
            // Duplicate each timestamp to draw the piecewise-constant DES queue exactly.
            series.getData().add(new XYChart.Data<>(point.time(), previous));
            series.getData().add(new XYChart.Data<>(point.time(), point.waiting()));
            previous = point.waiting();
        }
        queue.getData().setAll(java.util.List.of(series));
        branches.getChildren().clear();
        for (var branch : engine.branches()) {
            Label name = new Label(branch.bankName() + " · " + branch.name()); name.getStyleClass().add("field-label");
            Label percentage = new Label(String.format(Locale.US, "%.0f%%", branch.utilisation() * 100));
            Region spacer = new Region(); HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox heading = new HBox(name, spacer, percentage); heading.setAlignment(Pos.CENTER_LEFT);
            ProgressBar bar = new ProgressBar(branch.utilisation()); bar.setMaxWidth(Double.MAX_VALUE);
            VBox branchRow = new VBox(6, heading, bar);
            branchRow.setMinWidth(210); branchRow.setPrefWidth(240); branchRow.setMaxWidth(280);
            branches.getChildren().add(branchRow);
        }
    }
    private static Label value() { Label l = new Label("—"); l.getStyleClass().add("analytics-value"); return l; }
    private static VBox metric(String title, Label value) {
        Label l = new Label(title);
        l.getStyleClass().add("metric-title");
        l.setWrapText(true);
        VBox box = new VBox(4, l, value);
        box.setMinWidth(170);
        box.setPrefWidth(200);
        box.setMaxWidth(230);
        return box;
    }
}
