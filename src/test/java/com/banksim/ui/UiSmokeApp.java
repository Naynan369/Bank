package com.banksim.ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Spinner;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

/** Desktop-only smoke check. Run from a terminal using the compiled test classes and standalone JAR. */
public final class UiSmokeApp extends Application {
    @Override public void start(Stage stage) {
        SimulationView view = new SimulationView();
        stage.setScene(new Scene(view, 1440, 920));
        stage.show();
        Platform.runLater(() -> {
            try {
                Spinner<Integer> banks = find(view, "#bankCount", Spinner.class);
                banks.getValueFactory().setValue(4);
                find(view, "#bankNames", TextField.class).setText("Atlas, Harbor, Summit, Crest");
                find(view, "#newScenarioButton", Button.class).fire();
                check(find(view, "#accountTable", TableView.class).getItems().size() == 8,
                        "Scenario settings did not create eight accounts");

                TabPane tabs = find(view, "#workspaceTabs", TabPane.class);
                for (int index = 0; index < tabs.getTabs().size(); index++)
                    tabs.getSelectionModel().select(index);
                find(view, "#stepButton", Button.class).fire();
                find(view, "#finishButton", Button.class).fire();
                check(find(view, "#finishButton", Button.class).isDisabled(), "Run did not finish");
                check(!find(view, "#auditTable", TableView.class).getItems().isEmpty(), "Audit is empty");
                System.out.println("UI_SMOKE_PASSED");
                view.stop();
                stage.close();
                Platform.exit();
            } catch (Throwable error) {
                error.printStackTrace();
                System.exit(1);
            }
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static <T> T find(SimulationView view, String id, Class<T> type) {
        Object control = view.lookup(id);
        check(control != null, "Missing control " + id);
        return type.cast(control);
    }

}
