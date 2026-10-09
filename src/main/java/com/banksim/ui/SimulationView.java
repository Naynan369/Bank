package com.banksim.ui;

import com.banksim.domain.model.Account;
import com.banksim.domain.model.CustomerPriority;
import com.banksim.domain.model.LoanLedger;
import com.banksim.domain.strategy.QueueMode;
import com.banksim.engine.SimulationEngine;
import com.banksim.engine.SimulationEngine.AuditEntry;
import com.banksim.engine.SimulationEngine.BankView;
import com.banksim.engine.SimulationEngine.BranchView;
import com.banksim.engine.SimulationEngine.Config;
import com.banksim.engine.SimulationEngine.CustomerView;
import com.banksim.engine.SimulationEngine.Metrics;
import com.banksim.engine.SimulationEngine.Operation;
import com.banksim.engine.SimulationEngine.Status;
import com.banksim.event.SimulationEvent;
import com.banksim.service.ReportExporter;
import com.banksim.service.ScenarioStore;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.function.Function;

/** Builds the JavaFX interface and renders engine snapshots. Simulation rules stay in the engine. */
public final class SimulationView extends BorderPane {
    private record BranchChoice(String id, String label) {
        @Override public String toString() { return label; }
    }

    private SimulationEngine engine;
    private final Timeline playback = new Timeline();
    private boolean running;
    private boolean analyticsSelected;
    private final Label state = label("READY", "state-pill");
    private final Label clock = label("0.00", "metric-value");
    private final Label waiting = label("0", "metric-value");
    private final Label served = label("0", "metric-value");
    private final Label wait = label("0.00", "metric-value");
    private final Label utilisation = label("0%", "metric-value");
    private final Label resultSummary = label("", "muted");
    private final Label nextEvent = label("", "muted");
    private final Label lastEvent = label("", "event-message");
    private final Label formMessage = label("", "form-message");
    private final Label ledgerDetail = label("Select a customer to inspect its transaction.", "muted");
    private final FlowPane bankCards = new FlowPane(14, 14);
    private final FlowPane bankFinanceCards = new FlowPane(14, 14);
    private final FlowPane branchCards = new FlowPane(14, 14);
    private final Button run = button("▶  Run", "runButton", "primary");
    private final Button step = button("Next event →", "stepButton", "secondary");
    private final ComboBox<Double> speed = new ComboBox<>(FXCollections.observableArrayList(0.5, 1.0, 2.0, 4.0));
    private final Spinner<Integer> tellers = new Spinner<>(1, 4, 1);
    private final Spinner<Integer> branchCount = new Spinner<>(1, 4, 2);
    private final TextField arrivalMean = field("1.8", "arrivalMean");
    private final TextField serviceMean = field("8.0", "serviceMean");
    private final Spinner<Integer> population = new Spinner<>(0, 500, 36, 1);
    private final TextField seed = field("42", "seed");
    private final TextField openingBalance = field("1000.00", "openingBalance");
    private final TextField loanRate = field("5.0", "loanRate");
    private final TextField tellerCost = field("25.00", "tellerCost");
    private final ComboBox<Operation> operation = new ComboBox<>(FXCollections.observableArrayList(Operation.values()));
    private final ComboBox<Account> source = new ComboBox<>();
    private final ComboBox<Account> destination = new ComboBox<>();
    private final ComboBox<BranchChoice> serviceBranch = new ComboBox<>();
    private final TextField amount = field("100.00", "amount");
    private final TextField arrivalDelay = field("0", "arrivalDelay");
    private final Label manualHint = label("Service time follows this run’s settings. Loan repayments apply interest first.", "help-text");
    private final TableView<CustomerView> customerTable = table("customerTable");
    private final TableView<Account> accountTable = table("accountTable");
    private final TableView<LoanLedger.LoanView> loanTable = table("loanTable");
    private final TableView<SimulationEvent> eventTable = table("eventTable");

    private final ComboBox<QueueMode> queueMode = new ComboBox<>(FXCollections.observableArrayList(QueueMode.values()));
    private final ComboBox<CustomerPriority> customerPriority = new ComboBox<>(FXCollections.observableArrayList(CustomerPriority.values()));
    private final TableView<AuditEntry> auditTable = table("auditTable");
    private final TextField search = field("", "ledgerSearch");
    private final ComboBox<String> statusFilter = new ComboBox<>(FXCollections.observableArrayList("All statuses", "Scheduled", "Queued", "In service", "Completed", "Rejected"));
    private final AnalyticsPanel analytics = new AnalyticsPanel();
    private final ComparisonPanel comparison = new ComparisonPanel(() -> engine.config());
    private final ProgressBar progress = new ProgressBar(0);
    private final Label progressLabel = label("", "muted");
    private final Label context = label("", "network-tag");
    private final Button finish = button("Finish run", "finishButton", "secondary");

    public SimulationView() {
        setId("simulationRoot");
        getStyleClass().add("app");
        setPadding(new Insets(18, 22, 12, 22));
        setTop(header());
        TabPane workArea = workspaceTabs();
        workArea.setId("workspaceTabs");
        workArea.setMinWidth(0);
        HBox.setHgrow(workArea, Priority.ALWAYS);

        TabPane controls = sidebar();
        controls.setMinWidth(320);
        controls.setPrefWidth(340);
        controls.setMaxWidth(360);
        HBox content = new HBox(20, workArea, controls);
        setCenter(content);
        progress.setPrefWidth(180); progress.setId("runProgress");
        HBox progressRow = new HBox(10, lastEvent, grow(), progressLabel, progress);
        progressRow.setAlignment(Pos.CENTER_LEFT);
        lastEvent.setWrapText(true); lastEvent.setMaxWidth(760);
        VBox footer = new VBox(8, progressRow, label("SIMULATED USD  /  In-memory model  /  Playback speed never changes the result", "footnote"));
        footer.setPadding(new Insets(12, 0, 0, 0));
        setBottom(footer);
        playback.setCycleCount(Timeline.INDEFINITE);
        run.setOnAction(e -> toggleRun());
        step.setOnAction(e -> advance());
        speed.setOnAction(e -> { if (running) startPlayback(); });
        operation.valueProperty().addListener((o, old, value) -> { updateDestination(); updateManualHint(); });
        source.valueProperty().addListener((o, old, value) -> updateDestination());
        search.textProperty().addListener((o, a, b) -> refreshCustomers());
        statusFilter.valueProperty().addListener((o, a, b) -> refreshCustomers());
        finish.setOnAction(e -> { stop(); engine.runToCompletion(); refresh(); });
        newScenario();
    }

    private Node header() {
        Label eyebrow = label("OPERATIONS / SIMULATION LAB", "eyebrow");
        HBox titleRow = new HBox(14, label("Bank Simulation Studio", "page-title"), state);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        VBox titles = new VBox(5, eyebrow, titleRow, label("Model demand. Compare capacity. Understand every transaction.", "subtitle"));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button save = button("Save scenario", "saveScenarioButton", "secondary");
        Button load = button("Load scenario", "loadScenarioButton", "secondary");
        Button export = button("Export report", "exportReportButton", "primary");
        save.setOnAction(e -> saveScenario()); load.setOnAction(e -> loadScenario()); export.setOnAction(e -> exportReport());
        HBox fileActions = new HBox(8, save, load, export);
        fileActions.setAlignment(Pos.CENTER_RIGHT);
        VBox tools = new VBox(12, fileActions, context); tools.setAlignment(Pos.CENTER_RIGHT);
        HBox head = new HBox(titles, spacer, tools);
        head.setAlignment(Pos.CENTER_LEFT);
        speed.setValue(1.0);
        speed.setId("speed");
        speed.setPrefWidth(84);
        Button reset = button("Reset run", "resetButton", "secondary");
        reset.setOnAction(e -> resetCurrent());
        HBox controls = new HBox(10, run, step, finish, reset, label("Speed", "muted"), speed, grow(), nextEvent);
        controls.setAlignment(Pos.CENTER_LEFT);
        controls.setPadding(new Insets(9, 0, 9, 0));
        return new VBox(head, controls);
    }

    private Node metrics() {
        FlowPane row = new FlowPane(10, 10,
                metric("Simulation time", clock, "minutes"),
                metric("Waiting", waiting, "customers in queues"),
                metric("Served", served, "including rejections"),
                metric("Average wait", wait, "minutes · service started"),
                metric("Teller utilisation", utilisation, "time-weighted · all banks"));
        return row;
    }

    private VBox metric(String title, Label value, String hint) {
        Label titleLabel = label(title, "metric-title");
        titleLabel.setWrapText(true);
        Label hintLabel = label(hint, "metric-hint");
        hintLabel.setWrapText(true);
        VBox box = new VBox(4, titleLabel, value, hintLabel);
        box.getStyleClass().add("metric");
        box.setMinWidth(170);
        box.setPrefWidth(190);
        box.setMaxWidth(220);
        return box;
    }

    private TabPane workspaceTabs() {
        column(customerTable, "Customer", c -> c.label(), 96);
        column(customerTable, "Bank", CustomerView::bankId, 55);
        column(customerTable, "Class", c -> c.priority().toString(), 88);
        column(customerTable, "Transaction", c -> c.operation() == Operation.TRANSFER ? "Transfer" : c.operation().toString(), 105);
        column(customerTable, "Amount", c -> dollars(c.amount()), 95);
        column(customerTable, "Arrival", c -> time(c.arrival()), 70);
        column(customerTable, "Start", c -> time(c.started()), 65);
        column(customerTable, "Finish", c -> time(c.finished()), 65);
        column(customerTable, "Wait", c -> time(c.waitTime()), 65);
        column(customerTable, "Status", c -> statusText(c.status()), 110);
        customerTable.setRowFactory(table -> new TableRow<>() {
            @Override protected void updateItem(CustomerView item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("rejected-row", "serving-row");
                if (!empty && item != null) {
                    if (item.status() == Status.REJECTED) getStyleClass().add("rejected-row");
                    if (item.status() == Status.IN_SERVICE) getStyleClass().add("serving-row");
                }
            }
        });
        customerTable.getSelectionModel().selectedItemProperty().addListener((o, old, c) -> {
            if (c != null) ledgerDetail.setText(c.label() + " · " + c.bankId() + " / " + c.branchId() + " · " + c.sourceId()
                    + (c.destinationId() == null ? "" : " → " + c.destinationId())
                    + " · service " + time(c.serviceTime()) + " min · " + c.result());
        });
        ledgerDetail.setWrapText(true);
        search.setPromptText("Search customers, accounts, or banks…");
        HBox.setHgrow(search, Priority.ALWAYS);
        statusFilter.setValue("All statuses");
        statusFilter.setId("statusFilter");
        statusFilter.setPrefWidth(165);
        HBox searchRow = new HBox(12, search, statusFilter);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        VBox ledger = new VBox(16, searchRow, customerTable, ledgerDetail);
        ledger.getStyleClass().add("page-content");
        VBox.setVgrow(customerTable, Priority.ALWAYS);

        column(accountTable, "Account", Account::id, 150);
        column(accountTable, "Bank", Account::bankId, 100);
        column(accountTable, "Account holder", Account::owner, 200);
        column(accountTable, "Balance (USD)", a -> dollars(a.balance()), 180);
        column(loanTable, "Borrower account", LoanLedger.LoanView::accountId, 150);
        column(loanTable, "Bank", LoanLedger.LoanView::bankId, 90);
        column(loanTable, "Origin branch", LoanLedger.LoanView::branchId, 130);
        column(loanTable, "Principal", loan -> dollars(loan.principal()), 120);
        column(loanTable, "Interest due", loan -> dollars(loan.interestDue()), 120);
        column(loanTable, "Total due", loan -> dollars(loan.totalDue()), 120);
        column(eventTable, "Time (min)", e -> time(e.time()), 110);
        column(eventTable, "Event", e -> e.kind() == SimulationEvent.Kind.ARRIVAL ? "Customer arrival" : "Service completion", 220);
        column(eventTable, "Customer", e -> customerLabel(e.customerId()), 130);
        column(eventTable, "Branch", SimulationEvent::branchId, 120);
        column(eventTable, "Resource", e -> e.tellerIndex() < 0 ? "—" : "Teller " + (e.tellerIndex() + 1), 140);
        column(auditTable, "Time", a -> time(a.time()), 60);
        column(auditTable, "Customer", a -> customerLabel(a.customerId()), 75);
        column(auditTable, "Operation", a -> a.operation().toString(), 120);
        column(auditTable, "Account → destination", a -> a.sourceId() + (a.destinationId() == null ? "" : " → " + a.destinationId()), 180);
        column(auditTable, "Amount", a -> dollars(a.amount()), 85);
        column(auditTable, "Source before → after", a -> dollars(a.receipt().sourceBefore()) + " → " + dollars(a.receipt().sourceAfter()), 185);
        column(auditTable, "Principal repaid", a -> dollars(a.receipt().principalSettled()), 110);
        column(auditTable, "Interest paid", a -> dollars(a.receipt().interestSettled()), 100);
        column(auditTable, "Result", a -> a.receipt().message(), 200);
        responsiveColumns(customerTable, 840);
        responsiveColumns(auditTable, 1120);
        Label auditNote = label("One entry per completed service attempt. Full balances and loan repayment splits are available in Export report.", "muted");
        auditNote.setWrapText(true);
        VBox audit = tablePage(auditTable, auditNote);

        TabPane analyticsPages = new TabPane(
                new Tab("Queue analysis", scrollPanel(analytics)),
                new Tab("Staffing comparison", scrollPanel(comparison)));
        analyticsPages.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        Tab analyticsTab = new Tab("Analytics", analyticsPages);
        analyticsTab.setOnSelectionChanged(e -> { analyticsSelected = analyticsTab.isSelected(); if (analyticsSelected && engine != null) analytics.refresh(engine); });
        TabPane recordPages = new TabPane(
                new Tab("Customers", ledger),
                new Tab("Accounts", tablePage(accountTable)),
                new Tab("Loans", tablePage(loanTable,
                        label("Interest accrues on principal. Repayments apply interest first, then reduce principal.", "muted"))),
                new Tab("Audit trail", audit),
                new Tab("Events", tablePage(eventTable)));
        recordPages.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        TabPane tabs = new TabPane(
                new Tab("Overview", workspaceScroll(overview())),
                new Tab("Bank finances", workspaceScroll(bankFinances())),
                new Tab("Branches", workspaceScroll(branchOverview())),
                analyticsTab,
                new Tab("Records", recordPages));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        return tabs;
    }

    private VBox overview() {
        HBox heading = new HBox(label("Bank overview", "section-title"), grow(), resultSummary);
        heading.setAlignment(Pos.CENTER_LEFT);
        Label note = label("A quick summary across all banks. Open Bank finances or Branches for detailed measures.", "muted");
        note.setWrapText(true);
        VBox page = new VBox(18, heading, metrics(), bankCards, note);
        page.getStyleClass().add("page-content");
        return page;
    }

    private VBox bankFinances() {
        HBox heading = new HBox(label("Bank finances", "section-title"), grow());
        heading.setAlignment(Pos.CENTER_LEFT);
        Label note = label("Balance sheets aggregate reserves, loans, accrued interest, customer deposits and teller costs. Profit/loss is accrued interest revenue minus teller operating costs.", "muted");
        note.setWrapText(true);
        VBox page = new VBox(18, heading, bankFinanceCards, note);
        page.getStyleClass().add("page-content");
        return page;
    }

    private VBox branchOverview() {
        HBox heading = new HBox(label("Branch operations", "section-title"), grow(), resultSummary);
        heading.setAlignment(Pos.CENTER_LEFT);
        Label note = label("Queues, service times, transaction volume, cash flow and branch profit/loss.", "muted");
        note.setWrapText(true);
        VBox page = new VBox(18, heading, branchCards, note);
        page.getStyleClass().add("page-content");
        return page;
    }

    private static ScrollPane workspaceScroll(VBox page) {
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("workspace-scroll");
        scroll.setMinWidth(0);
        return scroll;
    }

    private static VBox tablePage(TableView<?> table, Node... extra) {
        VBox page = new VBox(14);
        page.getStyleClass().add("page-content");
        page.getChildren().add(table);
        page.getChildren().addAll(extra);
        VBox.setVgrow(table, Priority.ALWAYS);
        return page;
    }

    private TabPane sidebar() {
        TabPane tabs = new TabPane(
                new Tab("Scenario", scrollPanel(scenarioPanel())),
                new Tab("Add customer", scrollPanel(manualCustomerPanel())));
        tabs.setId("controlTabs");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        return tabs;
    }

    private VBox scenarioPanel() {
        queueMode.setId("queueMode"); queueMode.setValue(QueueMode.FIFO); queueMode.setMaxWidth(Double.MAX_VALUE);
        tellers.setId("tellers");
        branchCount.setId("branchCount");
        population.setId("population");
        tellers.setMaxWidth(Double.MAX_VALUE);
        branchCount.setMaxWidth(Double.MAX_VALUE);
        population.setMaxWidth(Double.MAX_VALUE);
        Button rebuild = button("Apply & start fresh", "newScenarioButton", "primary");
        rebuild.setMaxWidth(Double.MAX_VALUE);
        rebuild.setOnAction(e -> newScenario());
        Label explanation = label(String.format(Locale.ROOT,
                "Seed repeats the workload. %d%% request loans; other visits split evenly across deposits, withdrawals and transfers. FIFO ignores priority.",
                SimulationEngine.GENERATED_LOAN_SHARE_PERCENT), "help-text");
        explanation.setWrapText(true);
        VBox scenario = new VBox(16, label("Scenario settings", "section-title"),
                labelled("Queue policy", queueMode), labelled("Branches per bank", branchCount),
                labelled("Tellers per branch", tellers),
                labelled("Customers to generate", population),
                paired("Mean arrival gap · min", arrivalMean, "Mean service · min", serviceMean),
                paired("Random seed", seed, "Opening $ / account", openingBalance),
                paired("Annual loan rate · %", loanRate, "Teller cost · $ / hour", tellerCost),
                explanation, rebuild);
        scenario.getStyleClass().add("side-card");
        return scenario;
    }

    private VBox manualCustomerPanel() {
        customerPriority.setId("customerPriority");
        customerPriority.setValue(CustomerPriority.STANDARD);
        customerPriority.setMaxWidth(Double.MAX_VALUE);
        operation.setId("operation");
        operation.setValue(Operation.DEPOSIT);
        source.setId("sourceAccount");
        destination.setId("destinationAccount");
        serviceBranch.setId("serviceBranch");
        for (ComboBox<?> combo : new ComboBox<?>[]{operation, source, destination, serviceBranch}) combo.setMaxWidth(Double.MAX_VALUE);
        Button add = button("+  Add customer", "addCustomerButton", "secondary");
        add.setMaxWidth(Double.MAX_VALUE);
        add.setOnAction(e -> addCustomer());
        manualHint.setWrapText(true);
        formMessage.setWrapText(true);
        formMessage.setId("formMessage");
        VBox manual = new VBox(16, label("New customer", "section-title"),
                paired("Transaction", operation, "Service class", customerPriority), labelled("Account · source / borrower", source),
                labelled("Service branch", serviceBranch), labelled("Transfer destination", destination),
                paired("Amount · USD", amount, "Arrive in · min", arrivalDelay),
                manualHint, add, formMessage);
        manual.getStyleClass().add("side-card");
        return manual;
    }

    private void newScenario() {
        try {
            Config config = new Config(tellers.getValue(), Double.parseDouble(arrivalMean.getText()),
                    Double.parseDouble(serviceMean.getText()), population.getValue(), Long.parseLong(seed.getText()),
                    new BigDecimal(openingBalance.getText()), queueMode.getValue(), branchCount.getValue(),
                    new BigDecimal(loanRate.getText()).movePointLeft(2), new BigDecimal(tellerCost.getText()));
            installEngine(config);
            formMessage.setText("Scenario ready. Press Run or Next event.");
        } catch (IllegalArgumentException ex) { showError(ex); }
    }

    private void resetCurrent() {
        Config c = engine.config();
        tellers.getValueFactory().setValue(c.tellersPerBank());
        branchCount.getValueFactory().setValue(c.branchesPerBank());
        population.getValueFactory().setValue(c.customers());
        arrivalMean.setText(Double.toString(c.meanInterarrival()));
        serviceMean.setText(Double.toString(c.meanService()));
        seed.setText(Long.toString(c.seed()));
        openingBalance.setText(c.openingBalance().toPlainString());
        loanRate.setText(c.annualLoanInterestRate().movePointRight(2).stripTrailingZeros().toPlainString());
        tellerCost.setText(c.tellerCostPerHour().toPlainString());
        queueMode.setValue(c.queueMode());
        installEngine(c);
        formMessage.setText("Reset to the seeded scenario; added customers cleared.");
    }

    private void installEngine(Config config) {
        SimulationEngine next = new SimulationEngine(config);
        next.generateCustomers();
        stop();
        engine = next;
        comparison.clear();
        search.clear();
        statusFilter.setValue("All statuses");
        source.getItems().setAll(engine.accounts());
        source.getSelectionModel().selectFirst();
        updateDestination();
        ledgerDetail.setText("Select a customer to inspect its transaction.");
        refresh();
    }

    private void updateDestination() {
        if (engine == null) return;
        Account selected = source.getValue();
        destination.getItems().setAll(engine.accounts().stream()
                .filter(a -> selected == null || !a.bankId().equals(selected.bankId())).toList());
        destination.getSelectionModel().selectFirst();
        destination.setDisable(operation.getValue() != Operation.TRANSFER);
        BranchChoice previous = serviceBranch.getValue();
        var choices = engine.branches().stream()
                .filter(branch -> selected != null && branch.bankId().equals(selected.bankId()))
                .map(branch -> new BranchChoice(branch.id(), branch.bankName() + " · " + branch.name())).toList();
        serviceBranch.getItems().setAll(choices);
        choices.stream().filter(choice -> previous != null && choice.id().equals(previous.id())).findFirst()
                .ifPresentOrElse(serviceBranch.getSelectionModel()::select,
                        () -> { if (!choices.isEmpty()) serviceBranch.getSelectionModel().selectFirst(); });
        serviceBranch.setDisable(selected == null);
    }

    private void updateManualHint() {
        Operation selected = operation.getValue();
        if (selected == Operation.LOAN_ISSUANCE)
            manualHint.setText("The loan is credited to this account. Interest accrues at the scenario’s annual rate.");
        else if (selected == Operation.LOAN_REPAYMENT)
            manualHint.setText("Repay from this account. Payments apply accrued interest first, then principal.");
        else manualHint.setText("Service time follows this run’s settings. Rejected transactions still use teller time.");
    }

    private void addCustomer() {
        try {
            double delay = Double.parseDouble(arrivalDelay.getText());
            if (!Double.isFinite(delay) || delay < 0) throw new IllegalArgumentException("Arrival delay cannot be negative or infinite.");
            long id = engine.scheduleRandomService(operation.getValue(), source.getValue() == null ? null : source.getValue().id(),
                    destination.getValue() == null ? null : destination.getValue().id(),
                    new BigDecimal(amount.getText()), engine.time() + delay, customerPriority.getValue(),
                    serviceBranch.getValue() == null ? null : serviceBranch.getValue().id());
            formMessage.setText(customerLabel(id) + " scheduled at " + time(engine.time() + delay) + " min.");
            refresh();
        } catch (IllegalArgumentException ex) { showError(ex); }
    }

    private void showError(IllegalArgumentException ex) {
        String message = ex instanceof NumberFormatException ? "Enter valid numbers in the settings and amount fields." : ex.getMessage();
        formMessage.setText(message);
    }

    private void toggleRun() {
        if (running) { stop(); refresh(); }
        else if (engine.hasEvents()) { running = true; startPlayback(); refresh(); }
    }
    private void startPlayback() {
        playback.stop();
        playback.getKeyFrames().setAll(new KeyFrame(Duration.millis(750 / speed.getValue()), e -> advance()));
        playback.play();
    }
    public void stop() { playback.stop(); running = false; }
    private void advance() {
        engine.step();
        if (!engine.hasEvents()) stop();
        refresh();
    }

    private void refresh() {
        Metrics m = engine.metrics();
        clock.setText(time(m.time()));
        waiting.setText(Integer.toString(m.waiting()));
        served.setText(Integer.toString(m.served()));
        wait.setText(time(m.averageWait()));
        utilisation.setText(String.format(Locale.US, "%.0f%%", 100 * m.utilisation()));
        resultSummary.setText(m.completed() + " settled  ·  " + m.rejected() + " rejected");
        state.setText(running ? "RUNNING" : !engine.hasEvents() ? "FINISHED" : m.arrived() == 0 ? "READY" : "PAUSED");
        run.setText(running ? "Ⅱ  Pause" : "▶  Run");
        run.setDisable(!engine.hasEvents());
        step.setDisable(running || !engine.hasEvents());
        finish.setDisable(!engine.hasEvents());
        progress.setProgress(engine.customers().isEmpty() ? 0 : m.served() / (double) engine.customers().size());
        progressLabel.setText(m.served() + " / " + engine.customers().size() + " served");
        context.setText("SEED " + engine.config().seed() + "  /  " + engine.config().queueMode().name()
                + "  /  " + engine.banks().size() + " BANKS  /  " + engine.branches().size() + " BRANCHES");
        nextEvent.setText(engine.hasEvents() ? "Next at " + time(engine.events().getFirst().time()) + " min  ·  " + m.pendingEvents() + " events" : "Event calendar empty");
        lastEvent.setText(engine.lastEvent());
        bankCards.getChildren().setAll(engine.banks().stream().map(this::bankCard).toList());
        bankFinanceCards.getChildren().setAll(engine.banks().stream().map(this::bankFinanceCard).toList());
        branchCards.getChildren().setAll(engine.branches().stream().map(this::branchCard).toList());
        refreshCustomers();
        accountTable.getItems().setAll(engine.accounts());
        loanTable.getItems().setAll(engine.loans());
        eventTable.getItems().setAll(engine.events());
        auditTable.getItems().setAll(engine.audit().reversed());
        if (analyticsSelected) analytics.refresh(engine);
    }

    private void refreshCustomers() {
        if (engine == null) return;
        CustomerView selected = customerTable.getSelectionModel().getSelectedItem();
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        String filter = statusFilter.getValue();
        customerTable.getItems().setAll(engine.customers().stream()
                .filter(c -> filter == null || filter.equals("All statuses") || statusText(c.status()).equals(filter))
                .filter(c -> (c.label() + " " + c.bankId() + " " + c.branchId() + " " + c.sourceId() + " " + c.destinationId() + " " + c.priority()).toLowerCase(Locale.ROOT).contains(query)).toList());
        if (selected != null) customerTable.getItems().stream().filter(c -> c.id() == selected.id()).findFirst()
                .ifPresent(c -> customerTable.getSelectionModel().select(c));
        if (customerTable.getSelectionModel().getSelectedItem() == null)
            ledgerDetail.setText(customerTable.getItems().size() + " matching customers · Select a row to inspect its transaction.");
    }

    private void saveScenario() {
        File file = chooser("Save active scenario", "Scenario settings", "*.properties", "bank-scenario.properties").showSaveDialog(getScene().getWindow());
        if (file == null) return;
        try { new ScenarioStore().save(file.toPath(), engine.config()); formMessage.setText("Saved active settings. Manual customers and run progress are not included."); }
        catch (IOException ex) { fileError(ex); }
    }
    private void loadScenario() {
        File file = chooser("Load scenario and start fresh", "Scenario settings", "*.properties", null).showOpenDialog(getScene().getWindow());
        if (file == null) return;
        try {
            Config c = new ScenarioStore().load(file.toPath());
            installEngine(c);
            tellers.getValueFactory().setValue(c.tellersPerBank());
            branchCount.getValueFactory().setValue(c.branchesPerBank());
            population.getValueFactory().setValue(c.customers());
            arrivalMean.setText(Double.toString(c.meanInterarrival())); serviceMean.setText(Double.toString(c.meanService()));
            seed.setText(Long.toString(c.seed())); openingBalance.setText(c.openingBalance().toPlainString()); queueMode.setValue(c.queueMode());
            loanRate.setText(c.annualLoanInterestRate().movePointRight(2).stripTrailingZeros().toPlainString());
            tellerCost.setText(c.tellerCostPerHour().toPlainString());
            formMessage.setText("Loaded scenario. Ready to run from the beginning.");
        } catch (IOException | IllegalArgumentException ex) { fileError(ex); }
    }
    private void exportReport() {
        stop(); refresh();
        File file = chooser("Export current run report", "ZIP report", "*.zip", "bank-report.zip").showSaveDialog(getScene().getWindow());
        if (file == null) return;
        try { new ReportExporter().export(file.toPath(), engine); formMessage.setText("Report exported: summary, customers, audit, accounts, queue history and banks."); }
        catch (IOException ex) { fileError(ex); }
    }
    private static FileChooser chooser(String title, String description, String extension, String name) {
        FileChooser chooser = new FileChooser(); chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, extension));
        if (name != null) chooser.setInitialFileName(name);
        return chooser;
    }
    private void fileError(Exception ex) {
        Alert alert = new Alert(Alert.AlertType.ERROR, ex.getMessage(), ButtonType.OK);
        alert.initOwner(getScene().getWindow()); alert.setHeaderText("The file could not be processed"); alert.showAndWait();
    }

    private VBox bankCard(BankView bank) {
        Label badge = label(bank.id(), "bank-badge");
        badge.getStyleClass().add("bank-" + bank.id().toLowerCase(Locale.ROOT));
        HBox title = new HBox(8, badge, label(bank.name(), "bank-name"));
        title.setAlignment(Pos.CENTER_LEFT);
        VBox details = detailList(
                detailRow("Customers in system", bank.activeCustomers() + " · " + bank.transactionsProcessed() + " transactions processed"),
                detailRow("Total assets", dollars(bank.totalAssets())),
                detailRow("Equity", dollars(bank.equity())),
                detailRow("Loans outstanding", dollars(bank.outstandingLoanPrincipal())),
                detailRow("Profit / loss", dollars(bank.profitLoss())));
        VBox card = new VBox(10, title,
                label("Customer deposits  " + dollars(bank.customerDeposits()), "bank-balance"), details);
        card.getStyleClass().add("bank-card");
        card.setMinWidth(220);
        card.setPrefWidth(300);
        card.setMaxWidth(340);
        return card;
    }

    private VBox bankFinanceCard(BankView bank) {
        Label badge = label(bank.id(), "bank-badge");
        badge.getStyleClass().add("bank-" + bank.id().toLowerCase(Locale.ROOT));
        HBox title = new HBox(8, badge, label(bank.name(), "bank-name"));
        title.setAlignment(Pos.CENTER_LEFT);
        VBox details = detailList(
                detailRow("Cash reserves", dollars(bank.cashReserves())),
                detailRow("Funding shortfall", dollars(bank.fundingShortfall())),
                detailRow("Loans issued", dollars(bank.loansIssued())),
                detailRow("Principal outstanding", dollars(bank.outstandingLoanPrincipal())),
                detailRow("Interest receivable", dollars(bank.accruedInterestReceivable())),
                detailRow("Total assets", dollars(bank.totalAssets())),
                detailRow("Total liabilities", dollars(bank.totalLiabilities())),
                detailRow("Equity", dollars(bank.equity())),
                detailRow("Interest revenue", dollars(bank.interestRevenue())),
                detailRow("Teller costs", dollars(bank.tellerOperatingExpense())),
                detailRow("Profit / loss", dollars(bank.profitLoss())));
        VBox card = new VBox(10, title,
                label("Customer deposits  " + dollars(bank.customerDeposits()), "bank-balance"), details);
        card.getStyleClass().add("bank-card");
        card.setMinWidth(260);
        card.setPrefWidth(340);
        card.setMaxWidth(390);
        return card;
    }

    private VBox branchCard(BranchView branch) {
        Label badge = label(branch.id(), "bank-badge");
        badge.getStyleClass().add("bank-" + branch.bankId().toLowerCase(Locale.ROOT));
        HBox title = new HBox(8, badge, label(branch.bankName(), "bank-name"));
        title.setAlignment(Pos.CENTER_LEFT);
        Label branchName = label(branch.name(), "muted");
        FlowPane tellerRow = new FlowPane(6, 6);
        for (int i = 0; i < branch.tellers().size(); i++) {
            long id = branch.tellers().get(i);
            Label teller = label("T" + (i + 1) + "  ·  " + (id < 0 ? "Idle" : customerLabel(id)), id < 0 ? "teller-idle" : "teller-busy");
            tellerRow.getChildren().add(teller);
        }
        HBox queueTitle = new HBox(label("Customer queue", "metric-title"), grow(), label(branch.waitingCount() + " waiting", "muted"));
        FlowPane queue = new FlowPane(5, 5);
        queue.getStyleClass().add("queue-area");
        queue.setPrefHeight(32);
        if (branch.waiting().isEmpty()) queue.getChildren().add(label("Queue is clear", "queue-empty"));
        else {
            branch.waiting().stream().limit(6).forEach(id -> queue.getChildren().add(label(customerLabel(id), "customer-chip")));
            if (branch.waiting().size() > 6) queue.getChildren().add(label("+" + (branch.waiting().size() - 6), "customer-chip"));
        }
        VBox details = detailList(
                detailRow("Customers in system", branch.activeCustomers() + " · " + branch.transactionsProcessed() + " transactions processed"),
                detailRow("Average waiting time", String.format(Locale.US, "%.2f min", branch.averageWait())),
                detailRow("Average service time", String.format(Locale.US, "%.2f min", branch.averageServiceTime())),
                detailRow("Cash inflows", dollars(branch.cashInflows())),
                detailRow("Cash outflows", dollars(branch.cashOutflows())),
                detailRow("Loans issued", dollars(branch.loansIssued())),
                detailRow("Principal outstanding", dollars(branch.outstandingLoanPrincipal())),
                detailRow("Interest income", dollars(branch.interestRevenue())),
                detailRow("Teller operating costs", dollars(branch.tellerOperatingExpense())),
                detailRow("Branch profit / loss", dollars(branch.profitLoss())));
        ProgressBar load = new ProgressBar(branch.utilisation()); load.setMaxWidth(Double.MAX_VALUE);
        Label loadLabel = label(String.format(Locale.US, "Utilisation %.0f%%  ·  Average queue %.2f  ·  Peak %d",
                branch.utilisation() * 100, branch.averageQueue(), branch.peakQueue()), "muted");
        VBox card = new VBox(9, title, branchName, details, tellerRow, queueTitle, queue, load, loadLabel);
        card.getStyleClass().add("bank-card");
        card.setMinWidth(220);
        card.setPrefWidth(300);
        card.setMaxWidth(340);
        return card;
    }

    private static ScrollPane scrollPanel(VBox panel) {
        panel.setMinHeight(290);
        ScrollPane scroll = new ScrollPane(panel); scroll.setFitToWidth(true); scroll.setFitToHeight(true);
        scroll.getStyleClass().add("panel-scroll"); scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinHeight(0); return scroll;
    }
    private static <T> TableView<T> table(String id) {
        TableView<T> table = new TableView<>();
        table.setId(id);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(label("No matching records in this run.", "muted"));
        table.setMinHeight(90);
        table.setFixedCellSize(44);
        return table;
    }
    private static <T> void column(TableView<T> table, String title, Function<T, String> value, double width) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(data -> new ReadOnlyStringWrapper(value.apply(data.getValue())));
        column.setPrefWidth(width);
        column.setSortable(false);
        table.getColumns().add(column);
    }
    private static void responsiveColumns(TableView<?> table, double naturalWidth) {
        table.widthProperty().addListener((observable, oldWidth, newWidth) -> {
            var policy = newWidth.doubleValue() < naturalWidth
                    ? TableView.UNCONSTRAINED_RESIZE_POLICY
                    : TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN;
            if (table.getColumnResizePolicy() != policy) table.setColumnResizePolicy(policy);
        });
    }
    private static Label label(String text, String style) {
        Label label = new Label(text); label.getStyleClass().add(style); return label;
    }
    private static VBox detailList(Node... rows) {
        VBox list = new VBox(0, rows);
        list.getStyleClass().add("detail-list");
        return list;
    }
    private static HBox detailRow(String title, String value) {
        Label name = label(title, "detail-label");
        name.setWrapText(true);
        name.setMinWidth(0);
        HBox.setHgrow(name, Priority.ALWAYS);
        Label amount = label(value, "detail-value");
        amount.setAlignment(Pos.CENTER_RIGHT);
        amount.setTextAlignment(javafx.scene.text.TextAlignment.RIGHT);
        amount.setWrapText(true);
        amount.setMaxWidth(185);
        amount.setMinWidth(0);
        HBox row = new HBox(10, name, amount);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("detail-row");
        return row;
    }
    private static Button button(String text, String id, String style) {
        Button button = new Button(text); button.setId(id); button.getStyleClass().add(style); return button;
    }
    private static TextField field(String value, String id) {
        TextField field = new TextField(value); field.setId(id); return field;
    }
    private static VBox labelled(String title, Node field) {
        VBox box = new VBox(5, label(title, "field-label"), field); box.setMinWidth(0); return box;
    }
    private static HBox paired(String leftTitle, Node left, String rightTitle, Node right) {
        VBox a = labelled(leftTitle, left), b = labelled(rightTitle, right);
        a.setPrefWidth(120); b.setPrefWidth(120);
        HBox.setHgrow(a, Priority.ALWAYS); HBox.setHgrow(b, Priority.ALWAYS);
        return new HBox(10, a, b);
    }
    private static Region grow() { Region spacer = new Region(); HBox.setHgrow(spacer, Priority.ALWAYS); return spacer; }
    private static String time(double value) { return value < 0 ? "—" : String.format(Locale.US, "%.2f", value); }
    private static String dollars(BigDecimal value) { return String.format(Locale.US, "$%,.2f", value); }
    private static String customerLabel(long id) { return String.format("C%03d", id); }
    private static String statusText(Status status) {
        return switch (status) {
            case SCHEDULED -> "Scheduled"; case QUEUED -> "Queued"; case IN_SERVICE -> "In service";
            case COMPLETED -> "Completed"; case REJECTED -> "Rejected";
        };
    }
}
