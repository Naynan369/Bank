package com.banksim.ui;

import javafx.application.Application;

/** Entry point for the runnable JAR; JavaFX Application itself is launched from here. */
public final class BankSimulationLauncher {
    private BankSimulationLauncher() {}
    public static void main(String[] args) {
        Application.launch(BankSimulationApp.class, args);
    }
}
