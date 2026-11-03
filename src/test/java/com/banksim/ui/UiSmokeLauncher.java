package com.banksim.ui;

import javafx.application.Application;

/** Avoids Java's special JavaFX launcher path when using the standalone JAR. */
public final class UiSmokeLauncher {
    private UiSmokeLauncher() {}
    public static void main(String[] args) { Application.launch(UiSmokeApp.class, args); }
}
