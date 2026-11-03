package com.banksim.ui;

import com.banksim.engine.SimulationEngine.BankView;
import com.banksim.engine.SimulationEngine.BranchView;
import java.math.BigDecimal;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Renders the bank and branch summaries shown by the main screen. */
final class BankCards {
    private BankCards() {}

    static VBox overview(BankView bank) {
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

    static VBox finances(BankView bank) {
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

    static VBox branch(BranchView branch) {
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
    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }
    private static Region grow() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }
    private static String dollars(BigDecimal value) { return String.format(Locale.US, "$%,.2f", value); }
    private static String customerLabel(long id) { return String.format("C%03d", id); }
}
