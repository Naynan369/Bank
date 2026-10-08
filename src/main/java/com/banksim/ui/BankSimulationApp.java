package com.banksim.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class BankSimulationApp extends Application {
    private SimulationView view;
    @Override public void start(Stage stage) {
        view = new SimulationView();
        Scene scene = new Scene(view, 1440, 920);
        scene.getStylesheets().add(getClass().getResource("/simulation.css").toExternalForm());
        stage.setTitle("Bank Simulation Studio");
        stage.setMinWidth(1180);
        stage.setMinHeight(820);
        stage.setScene(scene);
        stage.show();
    }
    @Override public void stop() { if (view != null) view.stop(); }
    public static void main(String[] args) { launch(args); }
}
