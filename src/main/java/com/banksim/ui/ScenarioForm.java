package com.banksim.ui;

import com.banksim.domain.strategy.QueueMode;
import com.banksim.engine.SimulationEngine.Config;
import com.banksim.engine.SimulationEngine.OperationMix;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Owns scenario controls and their conversion to and from a validated configuration. */
final class ScenarioForm extends VBox {
    private final ComboBox<QueueMode> queueMode = new ComboBox<>(FXCollections.observableArrayList(QueueMode.values()));
    private final Spinner<Integer> banks = spinner(2, 8, 3, "bankCount");
    private final Spinner<Integer> accounts = spinner(1, 50, 2, "accountCount");
    private final Spinner<Integer> branches = spinner(1, 4, 2, "branchCount");
    private final Spinner<Integer> tellers = spinner(1, 4, 1, "tellers");
    private final Spinner<Integer> population = spinner(0, 500, 36, "population");
    private final TextField arrivalMean = field("1.8", "arrivalMean");
    private final TextField serviceMean = field("8.0", "serviceMean");
    private final TextField seed = field("42", "seed");
    private final TextField openingBalance = field("1000.00", "openingBalance");
    private final TextField loanRate = field("5.0", "loanRate");
    private final TextField tellerCost = field("25.00", "tellerCost");
    private final TextField bankNames = field("Atlas Bank, Harbor Bank, Summit Bank, Crest Bank", "bankNames");
    private final TextField depositShare = field("30", "depositShare");
    private final TextField withdrawalShare = field("30", "withdrawalShare");
    private final TextField transferShare = field("30", "transferShare");
    private final TextField loanShare = field("10", "loanShare");

    ScenarioForm(Runnable apply) {
        super(16);
        getStyleClass().add("side-card");
        queueMode.setId("queueMode");
        queueMode.setValue(QueueMode.FIFO);
        queueMode.setMaxWidth(Double.MAX_VALUE);
        Button rebuild = new Button("Apply & start fresh");
        rebuild.setId("newScenarioButton");
        rebuild.getStyleClass().add("primary");
        rebuild.setMaxWidth(Double.MAX_VALUE);
        rebuild.setOnAction(event -> apply.run());
        Label explanation = label("Seed repeats the workload. Transaction percentages must total 100. "
                + "Names are comma-separated; additional banks receive generated names. FIFO ignores priority.", "help-text");
        explanation.setWrapText(true);
        getChildren().addAll(label("Scenario settings", "section-title"),
                labelled("Queue policy", queueMode),
                paired("Banks", banks, "Accounts per bank", accounts),
                labelled("Bank names · comma-separated", bankNames),
                labelled("Branches per bank", branches), labelled("Tellers per branch", tellers),
                labelled("Customers to generate", population),
                paired("Deposits %", depositShare, "Withdrawals %", withdrawalShare),
                paired("Transfers %", transferShare, "Loans %", loanShare),
                paired("Mean arrival gap · min", arrivalMean, "Mean service · min", serviceMean),
                paired("Random seed", seed, "Opening $ / account", openingBalance),
                paired("Annual loan rate · %", loanRate, "Teller cost · $ / hour", tellerCost),
                explanation, rebuild);
    }

    Config readConfig() {
        String names = bankNames.getText().trim();
        return Config.builder()
                .tellersPerBank(tellers.getValue())
                .meanInterarrival(Double.parseDouble(arrivalMean.getText()))
                .meanService(Double.parseDouble(serviceMean.getText()))
                .customers(population.getValue())
                .seed(Long.parseLong(seed.getText()))
                .openingBalance(new BigDecimal(openingBalance.getText()))
                .queueMode(queueMode.getValue())
                .branchesPerBank(branches.getValue())
                .annualLoanInterestRate(new BigDecimal(loanRate.getText()).movePointLeft(2))
                .tellerCostPerHour(new BigDecimal(tellerCost.getText()))
                .bankCount(banks.getValue())
                .accountsPerBank(accounts.getValue())
                .bankNames(names.isEmpty() ? List.of()
                        : Arrays.stream(names.split(",", -1)).map(String::trim).toList())
                .operationMix(new OperationMix(Integer.parseInt(depositShare.getText()),
                        Integer.parseInt(withdrawalShare.getText()),
                        Integer.parseInt(transferShare.getText()), Integer.parseInt(loanShare.getText())))
                .build();
    }

    void show(Config config) {
        tellers.getValueFactory().setValue(config.tellersPerBank());
        banks.getValueFactory().setValue(config.bankCount());
        accounts.getValueFactory().setValue(config.accountsPerBank());
        branches.getValueFactory().setValue(config.branchesPerBank());
        population.getValueFactory().setValue(config.customers());
        arrivalMean.setText(Double.toString(config.meanInterarrival()));
        serviceMean.setText(Double.toString(config.meanService()));
        seed.setText(Long.toString(config.seed()));
        openingBalance.setText(config.openingBalance().toPlainString());
        loanRate.setText(config.annualLoanInterestRate().movePointRight(2).stripTrailingZeros().toPlainString());
        tellerCost.setText(config.tellerCostPerHour().toPlainString());
        bankNames.setText(String.join(", ", config.bankNames()));
        depositShare.setText(Integer.toString(config.operationMix().deposits()));
        withdrawalShare.setText(Integer.toString(config.operationMix().withdrawals()));
        transferShare.setText(Integer.toString(config.operationMix().transfers()));
        loanShare.setText(Integer.toString(config.operationMix().loans()));
        queueMode.setValue(config.queueMode());
    }

    private static Spinner<Integer> spinner(int min, int max, int value, String id) {
        Spinner<Integer> spinner = new Spinner<>(min, max, value);
        spinner.setId(id);
        spinner.setMaxWidth(Double.MAX_VALUE);
        return spinner;
    }
    private static TextField field(String value, String id) {
        TextField field = new TextField(value);
        field.setId(id);
        return field;
    }
    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }
    private static VBox labelled(String title, Node control) {
        VBox box = new VBox(5, label(title, "field-label"), control);
        box.setMinWidth(0);
        return box;
    }
    private static HBox paired(String leftTitle, Node left, String rightTitle, Node right) {
        VBox a = labelled(leftTitle, left);
        VBox b = labelled(rightTitle, right);
        a.setPrefWidth(120);
        b.setPrefWidth(120);
        HBox.setHgrow(a, Priority.ALWAYS);
        HBox.setHgrow(b, Priority.ALWAYS);
        return new HBox(10, a, b);
    }
}
