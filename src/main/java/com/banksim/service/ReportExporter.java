package com.banksim.service;

import com.banksim.engine.SimulationEngine;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Standard-library CSV/ZIP export. A report is an immutable snapshot of the current run. */
public final class ReportExporter {
    public void export(Path path, SimulationEngine engine) throws IOException {
        Path destination = path.toAbsolutePath();
        Path temporaryFile = Files.createTempFile(destination.getParent(), ".report-", ".tmp");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(
                    Files.newOutputStream(temporaryFile), StandardCharsets.UTF_8)) {
                addEntry(zip, "summary.csv", summary(engine));
                addEntry(zip, "customers.csv", customers(engine));
                addEntry(zip, "transaction-audit.csv", audit(engine));
                addEntry(zip, "accounts.csv", accounts(engine));
                addEntry(zip, "queue-history.csv", queueHistory(engine));
                addEntry(zip, "banks.csv", banks(engine));
                addEntry(zip, "README.txt", readme());
            }
            Files.move(temporaryFile, destination, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    private static String summary(SimulationEngine engine) {
        var metrics = engine.metrics();
        var config = engine.config();
        var banks = engine.banks();
        return row("Metric", "Value")
                + row("Status", !engine.generated() && engine.customers().isEmpty() ? "Ready"
                        : engine.hasEvents() ? "Partial run" : "Finished")
                + row("Seed", config.seed())
                + row("Queue policy", config.queueMode())
                + row("Banks", banks.size())
                + row("Accounts per bank", config.accountsPerBank())
                + row("Total accounts", engine.accounts().size())
                + row("Branches per bank", config.branchesPerBank())
                + row("Total branches", engine.branches().size())
                + row("Tellers per branch", config.tellersPerBank())
                + row("Generated customers", config.customers())
                + row("Configured deposit probability %", config.operationMix().deposits())
                + row("Configured withdrawal probability %", config.operationMix().withdrawals())
                + row("Configured transfer probability %", config.operationMix().transfers())
                + row("Configured loan request probability %", config.operationMix().loans())
                + row("Generated loan requests", engine.generatedLoanRequests())
                + row("Observed loan request share %", config.customers() == 0 ? 0
                        : engine.generatedLoanRequests() * 100.0 / config.customers())
                + row("Generated loan minimum", SimulationEngine.GENERATED_LOAN_MIN_AMOUNT)
                + row("Generated loan maximum", SimulationEngine.GENERATED_LOAN_MAX_AMOUNT)
                + row("Generated loan amount step", SimulationEngine.GENERATED_LOAN_AMOUNT_STEP)
                + row("Total scheduled customers", engine.customers().size())
                + row("Mean arrival gap minutes", config.meanInterarrival())
                + row("Mean service minutes", config.meanService())
                + row("Opening balance per account", config.openingBalance())
                + row("Annual simple loan rate %", config.annualLoanInterestRate().movePointRight(2))
                + row("Teller operating cost per hour", config.tellerCostPerHour())
                + row("Customer deposits", sumBanks(banks, SimulationEngine.BankView::customerDeposits))
                + row("Loans issued", sumBanks(banks, SimulationEngine.BankView::loansIssued))
                + row("Outstanding loan principal", sumBanks(banks, SimulationEngine.BankView::outstandingLoanPrincipal))
                + row("Accrued interest receivable", sumBanks(banks, SimulationEngine.BankView::accruedInterestReceivable))
                + row("Total assets", sumBanks(banks, SimulationEngine.BankView::totalAssets))
                + row("Total liabilities", sumBanks(banks, SimulationEngine.BankView::totalLiabilities))
                + row("Equity", sumBanks(banks, SimulationEngine.BankView::equity))
                + row("Interest revenue", sumBanks(banks, SimulationEngine.BankView::interestRevenue))
                + row("Teller operating expense", sumBanks(banks, SimulationEngine.BankView::tellerOperatingExpense))
                + row("Profit or loss", sumBanks(banks, SimulationEngine.BankView::profitLoss))
                + row("Simulation minutes", metrics.time())
                + row("Served", metrics.served())
                + row("Settled", metrics.completed())
                + row("Rejected", metrics.rejected())
                + row("Average wait minutes (started)", metrics.averageWait())
                + row("P95 wait minutes (nearest rank; started)", metrics.p95Wait())
                + row("Share started within 5 minutes", metrics.serviceLevel())
                + row("Average time in system minutes (served)", metrics.averageTimeInSystem())
                + row("Time weighted teller utilisation", metrics.utilisation())
                + row("Time weighted average queue", metrics.averageQueue())
                + row("Peak network queue", metrics.peakQueue())
                + row("Served per simulated hour", metrics.throughputPerHour())
                + row("Deposited", metrics.deposited())
                + row("Withdrawn", metrics.withdrawn())
                + row("Total closing balance", metrics.totalBalance());
    }

    private static String customers(SimulationEngine engine) {
        StringBuilder csv = new StringBuilder(row(
                "Customer", "Bank", "Branch", "Priority", "Operation", "Source", "Destination", "Amount",
                "Arrival", "Service duration", "Start", "Finish", "Wait", "Status", "Outcome"));
        for (var customer : engine.customers()) {
            csv.append(row(
                    customer.label(), customer.bankId(), customer.branchId(), customer.priority(), customer.operation(),
                    customer.sourceId(), customer.destinationId(), customer.amount(), customer.arrival(),
                    customer.serviceTime(), optionalTime(customer.started()), optionalTime(customer.finished()),
                    optionalTime(customer.waitTime()), customer.status(), customer.result()));
        }
        return csv.toString();
    }

    private static String audit(SimulationEngine engine) {
        StringBuilder csv = new StringBuilder(row(
                "Customer", "Time", "Operation", "Source", "Destination", "Amount", "Accepted",
                "Source before", "Source after", "Destination before", "Destination after",
                "Principal repaid", "Interest paid", "Outcome"));
        for (var event : engine.audit()) {
            var receipt = event.receipt();
            csv.append(row(
                    event.customerId(), event.time(), event.operation(), event.sourceId(),
                    event.destinationId(), event.amount(), receipt.accepted(), receipt.sourceBefore(),
                    receipt.sourceAfter(), receipt.destinationBefore(), receipt.destinationAfter(),
                    receipt.principalSettled(), receipt.interestSettled(), receipt.message()));
        }
        return csv.toString();
    }

    private static String accounts(SimulationEngine engine) {
        StringBuilder csv = new StringBuilder(row("Account", "Bank", "Holder", "Balance USD",
                "Loan principal", "Interest due", "Total loan due", "Loan branch"));
        var loans = engine.loans().stream().collect(Collectors.toMap(
                com.banksim.domain.model.LoanLedger.LoanView::accountId, loan -> loan));
        for (var account : engine.accounts()) {
            var loan = loans.get(account.id());
            csv.append(row(account.id(), account.bankId(), account.owner(), account.balance(),
                    loan == null ? "" : loan.principal(), loan == null ? "" : loan.interestDue(),
                    loan == null ? "" : loan.totalDue(), loan == null ? "" : loan.branchId()));
        }
        return csv.toString();
    }

    private static String queueHistory(SimulationEngine engine) {
        StringBuilder csv = new StringBuilder(row(
                "Time minutes", "Waiting after event", "Busy tellers after event"));
        for (var point : engine.history()) {
            csv.append(row(point.time(), point.waiting(), point.busy()));
        }
        return csv.toString();
    }

    private static java.math.BigDecimal sumBanks(
            java.util.List<SimulationEngine.BankView> banks,
            java.util.function.Function<SimulationEngine.BankView, java.math.BigDecimal> field) {
        return banks.stream().map(field).reduce(com.banksim.domain.model.Money.ZERO, java.math.BigDecimal::add);
    }

    private static String banks(SimulationEngine engine) {
        StringBuilder csv = new StringBuilder(row("Level", "Bank", "Branch", "Customer deposits",
                "Customers currently in system", "Transactions processed", "Average wait minutes", "Average service minutes",
                "Cash inflows", "Cash outflows", "Utilisation", "Average queue", "Peak queue",
                "Cash reserves", "Funding shortfall", "Loans issued", "Outstanding loan principal",
                "Accrued interest receivable", "Total assets", "Total liabilities", "Equity",
                "Interest revenue", "Teller operating expense", "Profit or loss"));
        for (var bank : engine.banks()) {
            csv.append(row("Bank", bank.name(), "", bank.customerDeposits(), bank.activeCustomers(),
                    bank.transactionsProcessed(), bank.averageWait(), bank.averageServiceTime(), bank.cashInflows(),
                    bank.cashOutflows(), bank.utilisation(), bank.averageQueue(), bank.peakQueue(),
                    bank.cashReserves(), bank.fundingShortfall(), bank.loansIssued(), bank.outstandingLoanPrincipal(),
                    bank.accruedInterestReceivable(), bank.totalAssets(), bank.totalLiabilities(), bank.equity(),
                    bank.interestRevenue(), bank.tellerOperatingExpense(), bank.profitLoss()));
        }
        for (var branch : engine.branches()) {
            csv.append(row("Branch", branch.bankName(), branch.name(), "", branch.activeCustomers(),
                    branch.transactionsProcessed(), branch.averageWait(), branch.averageServiceTime(),
                    branch.cashInflows(), branch.cashOutflows(), branch.utilisation(), branch.averageQueue(),
                    branch.peakQueue(), "", "", branch.loansIssued(), branch.outstandingLoanPrincipal(), "", "", "", "",
                    branch.interestRevenue(), branch.tellerOperatingExpense(), branch.profitLoss()));
        }
        return csv.toString();
    }

    private static String readme() {
        return "Bank Simulation Studio\n"
                + "All times are simulated minutes. All amounts are simulated USD.\n"
                + "Loan interest is simple interest on principal, accrued at the configured annual rate.\n"
                + "Revenue consists of loan interest; no transaction fees are charged.\n"
                + "Profit or loss describes only the simulated period; short runs accrue little annual interest.\n"
                + "Loan repayments settle accrued interest first, then principal. Teller costs accrue per staffed teller-hour.\n"
                + "Bank assets include cash reserves, outstanding loan principal and accrued interest receivable.\n"
                + "Liabilities include customer deposits, accrued teller costs and any reserve funding shortfall.\n"
                + "Equity is assets minus liabilities; profit or loss is accrued interest revenue minus teller costs.\n"
                + "Reports may describe a partial run. Rejected attempts count as served.\n"
                + "Queue history records post-event state; equal-time events remain in processing order.\n"
                + "Transactions are simulated; no real funds or services are connected.\n";
    }

    private static Object optionalTime(double value) {
        return value < 0 ? "" : value;
    }

    static String row(Object... values) {
        return Arrays.stream(values)
                .map(ReportExporter::csvValue)
                .collect(Collectors.joining(",")) + "\r\n";
    }

    private static String csvValue(Object value) {
        String text = value == null ? "" : value.toString();
        String trimmed = text.stripLeading();
        boolean formulaLike = !trimmed.isEmpty() && "=+@-".indexOf(trimmed.charAt(0)) >= 0;
        boolean startsWithControl = !text.isEmpty()
                && (text.charAt(0) == '\t' || text.charAt(0) == '\r');

        // Prefix untrusted text that could be interpreted as a spreadsheet formula.
        if (!(value instanceof Number) && !text.isEmpty() && (startsWithControl || formulaLike)) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private static void addEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
