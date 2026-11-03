package com.banksim.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import com.banksim.domain.model.*;
import com.banksim.domain.strategy.QueueMode;
import com.banksim.domain.transaction.*;
import com.banksim.event.SimulationEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Locale;

/** Pure Java DES. No UI, wall-clock timers, threads, file storage, or login logic. */
public final class SimulationEngine {
    public static final int GENERATED_LOAN_MIN_AMOUNT = 5_000;
    public static final int GENERATED_LOAN_MAX_AMOUNT = 10_000;
    public static final int GENERATED_LOAN_AMOUNT_STEP = 500;

    public enum Operation {
        DEPOSIT("Deposit"), WITHDRAWAL("Withdrawal"), TRANSFER("Inter-bank transfer"),
        LOAN_ISSUANCE("Issue loan"), LOAN_REPAYMENT("Repay loan");
        private final String label;
        Operation(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }
    public enum Status { SCHEDULED, QUEUED, IN_SERVICE, COMPLETED, REJECTED }

    /** Percentages for the four operations created by the workload generator. */
    public record OperationMix(int deposits, int withdrawals, int transfers, int loans) {
        public OperationMix {
            if (deposits < 0 || withdrawals < 0 || transfers < 0 || loans < 0
                    || (long) deposits + withdrawals + transfers + loans != 100)
                throw new IllegalArgumentException("Generated transaction percentages must be non-negative and total 100.");
        }
        public static OperationMix defaults() { return new OperationMix(30, 30, 30, 10); }
        public Operation choose(int draw) {
            if (draw < 0 || draw >= 100) throw new IllegalArgumentException("Percentage draw must be 0–99.");
            if (draw < loans) return Operation.LOAN_ISSUANCE;
            if (draw < loans + deposits) return Operation.DEPOSIT;
            if (draw < loans + deposits + withdrawals) return Operation.WITHDRAWAL;
            return Operation.TRANSFER;
        }
    }

    public record Config(int tellersPerBank, double meanInterarrival, double meanService,
                         int customers, long seed, BigDecimal openingBalance, QueueMode queueMode,
                         int branchesPerBank, BigDecimal annualLoanInterestRate,
                         BigDecimal tellerCostPerHour, int bankCount, int accountsPerBank,
                         List<String> bankNames, OperationMix operationMix) {
        private static final BigDecimal DEFAULT_ANNUAL_RATE = new BigDecimal("0.05");
        private static final BigDecimal DEFAULT_TELLER_COST = new BigDecimal("25.00");
        private static final List<String> DEFAULT_BANK_NAMES = List.of(
                "Atlas Bank", "Harbor Bank", "Summit Bank", "Crest Bank");
        public Config(int tellersPerBank, double meanInterarrival, double meanService,
                      int customers, long seed, BigDecimal openingBalance, QueueMode queueMode,
                      int branchesPerBank, BigDecimal annualLoanInterestRate,
                      BigDecimal tellerCostPerHour, int bankCount, int accountsPerBank) {
            this(tellersPerBank, meanInterarrival, meanService, customers, seed, openingBalance,
                    queueMode, branchesPerBank, annualLoanInterestRate, tellerCostPerHour,
                    bankCount, accountsPerBank, DEFAULT_BANK_NAMES, OperationMix.defaults());
        }
        public Config {
            if (tellersPerBank < 1 || tellersPerBank > 4)
                throw new IllegalArgumentException("Choose 1–4 tellers per branch.");
            if (branchesPerBank < 1 || branchesPerBank > 4)
                throw new IllegalArgumentException("Choose 1–4 branches per bank.");
            if (bankCount < 2 || bankCount > 8)
                throw new IllegalArgumentException("Choose 2–8 banks.");
            if (accountsPerBank < 1 || accountsPerBank > 50)
                throw new IllegalArgumentException("Choose 1–50 accounts per bank.");
            positiveTime(meanInterarrival, "Mean arrival gap");
            positiveTime(meanService, "Mean service time");
            if (customers < 0 || customers > 500)
                throw new IllegalArgumentException("Choose 0–500 customers.");
            openingBalance = Money.nonNegative(openingBalance);
            if (queueMode == null) throw new IllegalArgumentException("Choose a queue policy.");
            if (operationMix == null) throw new IllegalArgumentException("Choose a generated transaction mix.");
            if (bankNames == null || bankNames.size() > 8)
                throw new IllegalArgumentException("Provide at most eight bank names.");
            if (bankNames.stream().anyMatch(Objects::isNull))
                throw new IllegalArgumentException("Bank names cannot be null.");
            bankNames = List.copyOf(bankNames);
            HashSet<String> uniqueNames = new HashSet<>();
            for (String name : bankNames) {
                if (name.isBlank() || name.contains(",") || !uniqueNames.add(name.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Bank names must be distinct, non-blank and contain no commas.");
            }
            for (int i = bankNames.size(); i < bankCount; i++) {
                if (!uniqueNames.add(("Bank " + (i + 1)).toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException("Generated bank names must not duplicate custom names.");
            }
            if (annualLoanInterestRate == null || annualLoanInterestRate.signum() < 0
                    || annualLoanInterestRate.compareTo(BigDecimal.ONE) > 0)
                throw new IllegalArgumentException("Annual loan interest rate must be between 0% and 100%.");
            try { annualLoanInterestRate = annualLoanInterestRate.setScale(4, RoundingMode.UNNECESSARY); }
            catch (ArithmeticException exception) { throw new IllegalArgumentException("Use no more than four decimal places for the loan rate."); }
            tellerCostPerHour = Money.nonNegative(tellerCostPerHour);
        }
        public static Config defaults() {
            return builder().build();
        }
        public static Builder builder() { return new Builder(); }
        public Builder toBuilder() { return new Builder(this); }
        public String bankName(int index) {
            return index < bankNames.size() ? bankNames.get(index) : "Bank " + (index + 1);
        }

        /** Names each optional setting while the record remains immutable and validated. */
        public static final class Builder {
            private int tellersPerBank = 1, customers = 36, branchesPerBank = 2, bankCount = 3, accountsPerBank = 2;
            private double meanInterarrival = 1.8, meanService = 8.0;
            private long seed = 42;
            private BigDecimal openingBalance = new BigDecimal("1000.00");
            private QueueMode queueMode = QueueMode.FIFO;
            private BigDecimal annualLoanInterestRate = DEFAULT_ANNUAL_RATE;
            private BigDecimal tellerCostPerHour = DEFAULT_TELLER_COST;
            private List<String> bankNames = DEFAULT_BANK_NAMES;
            private OperationMix operationMix = OperationMix.defaults();

            private Builder() {}
            private Builder(Config config) {
                tellersPerBank = config.tellersPerBank;
                meanInterarrival = config.meanInterarrival;
                meanService = config.meanService;
                customers = config.customers;
                seed = config.seed;
                openingBalance = config.openingBalance;
                queueMode = config.queueMode;
                branchesPerBank = config.branchesPerBank;
                annualLoanInterestRate = config.annualLoanInterestRate;
                tellerCostPerHour = config.tellerCostPerHour;
                bankCount = config.bankCount;
                accountsPerBank = config.accountsPerBank;
                bankNames = config.bankNames;
                operationMix = config.operationMix;
            }
            public Builder tellersPerBank(int value) { tellersPerBank = value; return this; }
            public Builder meanInterarrival(double value) { meanInterarrival = value; return this; }
            public Builder meanService(double value) { meanService = value; return this; }
            public Builder customers(int value) { customers = value; return this; }
            public Builder seed(long value) { seed = value; return this; }
            public Builder openingBalance(BigDecimal value) { openingBalance = value; return this; }
            public Builder queueMode(QueueMode value) { queueMode = value; return this; }
            public Builder branchesPerBank(int value) { branchesPerBank = value; return this; }
            public Builder annualLoanInterestRate(BigDecimal value) { annualLoanInterestRate = value; return this; }
            public Builder tellerCostPerHour(BigDecimal value) { tellerCostPerHour = value; return this; }
            public Builder bankCount(int value) { bankCount = value; return this; }
            public Builder accountsPerBank(int value) { accountsPerBank = value; return this; }
            public Builder bankNames(List<String> value) { bankNames = value; return this; }
            public Builder operationMix(OperationMix value) { operationMix = value; return this; }

            public Config build() {
                return new Config(tellersPerBank, meanInterarrival, meanService, customers, seed,
                        openingBalance, queueMode, branchesPerBank, annualLoanInterestRate,
                        tellerCostPerHour, bankCount, accountsPerBank, bankNames, operationMix);
            }
        }
    }

    public record CustomerView(long id, String bankId, String branchId, Operation operation, String sourceId,
                               String destinationId, BigDecimal amount, double arrival,
                               double serviceTime, double started, double finished,
                               Status status, String result, CustomerPriority priority) {
        public String label() { return String.format("C%03d", id); }
        public double waitTime() { return started < 0 ? -1 : started - arrival; }
    }
    public record BranchView(String id, String bankId, String bankName, String name,
                             List<Long> tellers, List<Long> waiting, int waitingCount,
                             int activeCustomers, int transactionsProcessed,
                             double averageWait, double averageServiceTime,
                             BigDecimal cashInflows, BigDecimal cashOutflows,
                             double utilisation, double averageQueue, int peakQueue,
                             BigDecimal loansIssued, BigDecimal outstandingLoanPrincipal,
                             BigDecimal principalRepaid, BigDecimal interestRevenue,
                             BigDecimal tellerOperatingExpense, BigDecimal profitLoss) {}
    public record BankView(String id, String name, BigDecimal customerDeposits,
                           List<Long> tellers, List<Long> waiting, int waitingCount,
                           int activeCustomers, int transactionsProcessed,
                           double averageWait, double averageServiceTime,
                           BigDecimal cashInflows, BigDecimal cashOutflows,
                           double utilisation, double averageQueue, int peakQueue,
                           BigDecimal cashReserves, BigDecimal fundingShortfall,
                           BigDecimal loansIssued, BigDecimal outstandingLoanPrincipal,
                           BigDecimal accruedInterestReceivable, BigDecimal totalAssets,
                           BigDecimal totalLiabilities, BigDecimal equity,
                           BigDecimal interestRevenue, BigDecimal tellerOperatingExpense,
                           BigDecimal profitLoss,
                           List<BranchView> branches) {}
    public record Metrics(double time, int arrived, int served, int completed, int rejected,
                          int waiting, int busyTellers, int pendingEvents, double averageWait,
                          double averageQueue, double utilisation, BigDecimal totalBalance,
                          BigDecimal deposited, BigDecimal withdrawn, double p95Wait, double serviceLevel,
                          double averageTimeInSystem, double throughputPerHour, int peakQueue) {}
    public record HistoryPoint(double time, int waiting, int busy) {}
    public record AuditEntry(long customerId, double time, Operation operation, String sourceId,
                             String destinationId, BigDecimal amount, BankTransaction.Receipt receipt) {}

    private static final class Customer {
        final long id;
        final String bankId, branchId, sourceId, destinationId;
        final Operation operation;
        final BankTransaction transaction;
        final CustomerPriority priority;
        final BigDecimal amount;
        final double arrival, serviceTime;
        double started = -1, finished = -1;
        Status status = Status.SCHEDULED;
        String result = "Awaiting arrival";
        Customer(long id, String bankId, String branchId, Operation operation, String sourceId,
                 String destinationId, BigDecimal amount, double arrival, double serviceTime, CustomerPriority priority) {
            this.id = id; this.bankId = bankId; this.branchId = branchId; this.operation = operation;
            this.sourceId = sourceId; this.destinationId = destinationId; this.amount = amount;
            this.arrival = arrival; this.serviceTime = serviceTime; this.priority = priority;
            transaction = switch (operation) {
                case DEPOSIT -> new DepositTransaction(sourceId, amount);
                case WITHDRAWAL -> new WithdrawalTransaction(sourceId, amount);
                case TRANSFER -> new TransferTransaction(sourceId, destinationId, amount);
                case LOAN_ISSUANCE -> new LoanIssuanceTransaction(sourceId, amount);
                case LOAN_REPAYMENT -> new LoanRepaymentTransaction(sourceId, amount);
            };
        }
        CustomerView view() {
            return new CustomerView(id, bankId, branchId, operation, sourceId, destinationId, amount,
                    arrival, serviceTime, started, finished, status, result, priority);
        }
    }

    private final Config config;
    private final Random random;
    private final Map<String, Bank> banks = new LinkedHashMap<>();
    private final Map<String, Branch> branches = new LinkedHashMap<>();
    private final AccountLedger ledger;
    private final LoanLedger loanLedger = new LoanLedger();
    private final Map<Long, Customer> customers = new LinkedHashMap<>();
    private final PriorityQueue<SimulationEvent> calendar = new PriorityQueue<>();
    private final List<HistoryPoint> history = new ArrayList<>();
    private final List<AuditEntry> audit = new ArrayList<>();
    private long nextCustomer = 1, nextSequence;
    private boolean generated;
    private int generatedLoanRequests;
    private int peakQueue;
    private double clock, queueArea, busyArea, totalWait;
    private int arrived, started, served, completed, rejected;
    private String lastEvent = "Ready. Step to the first customer arrival.";

    /** Creates an empty event calendar. Population generation is explicit. */
    public SimulationEngine(Config config) {
        this.config = Objects.requireNonNull(config);
        random = new Random(config.seed());
        List<Account> opening = new ArrayList<>();
        String[][] bankSeeds = {
                {"ATL", "Ava", "Noah"},
                {"HBR", "Maya", "Leo"},
                {"SMT", "Zoe", "Omar"},
                {"CRS", "Iris", "Eli"}
        };
        for (int i = 0; i < config.bankCount(); i++) {
            String[] seed = i < bankSeeds.length ? bankSeeds[i]
                    : new String[]{String.format(Locale.ROOT, "B%02d", i + 1), "Customer 1", "Customer 2"};
            addBank(opening, seed[0], config.bankName(i), seed[1], seed[2]);
        }
        ledger = new AccountLedger(opening);
        history.add(new HistoryPoint(0, 0, 0));
    }

    private void addBank(List<Account> opening, String id, String name, String first, String second) {
        List<Branch> bankBranches = new ArrayList<>();
        for (int i = 0; i < config.branchesPerBank(); i++) {
            String branchId = id + "-B" + (i + 1);
            String branchName = i == 0 ? "Main Branch" : "Branch " + (i + 1);
            bankBranches.add(new Branch(branchId, id, branchName, config.tellersPerBank(),
                    config.queueMode().createPolicy()));
        }
        Bank bank = new Bank(id, name, bankBranches);
        bank.setOpeningCashReserve(config.openingBalance().multiply(BigDecimal.valueOf(config.accountsPerBank())));
        banks.put(id, bank);
        bank.branches().forEach(branch -> branches.put(branch.id(), branch));
        for (int i = 1; i <= config.accountsPerBank(); i++) {
            String owner = i == 1 ? first : i == 2 ? second : name + " customer " + i;
            opening.add(new Account(id + "-" + String.format(Locale.ROOT, "%02d", i), id,
                    owner, config.openingBalance()));
        }
    }

    /** Exponential gaps form a Poisson arrival process; service durations are exponential too. */
    public void generateCustomers() {
        if (generated) throw new IllegalStateException("This run already has its generated workload.");
        generated = true;
        double at = clock;
        List<Account> choices = accounts();
        for (int i = 0; i < config.customers(); i++) {
            at += exponential(config.meanInterarrival());
            Account source = choices.get(random.nextInt(choices.size()));
            Operation op = config.operationMix().choose(random.nextInt(100));
            String destination = null;
            if (op == Operation.TRANSFER) {
                List<Account> otherBanks = choices.stream().filter(a -> !a.bankId().equals(source.bankId())).toList();
                destination = otherBanks.get(random.nextInt(otherBanks.size())).id();
            }
            BigDecimal amount = op == Operation.LOAN_ISSUANCE
                    ? BigDecimal.valueOf(GENERATED_LOAN_MIN_AMOUNT
                            + random.nextInt((GENERATED_LOAN_MAX_AMOUNT - GENERATED_LOAN_MIN_AMOUNT)
                                    / GENERATED_LOAN_AMOUNT_STEP + 1) * GENERATED_LOAN_AMOUNT_STEP)
                            .setScale(2)
                    : BigDecimal.valueOf(25 + random.nextInt(38) * 25L).setScale(2);
            Bank bank = banks.get(source.bankId());
            String branchId = bank.nextBranch().id();
            scheduleOnBranch(op, source.id(), destination, amount, at, exponential(config.meanService()),
                    (i + 1) % 5 == 0 ? CustomerPriority.PRIORITY : CustomerPriority.STANDARD, branchId);
            if (op == Operation.LOAN_ISSUANCE) generatedLoanRequests++;
        }
    }

    public long scheduleRandomService(Operation op, String source, String destination,
                                      BigDecimal amount, double arrival) {
        return scheduleRandomService(op, source, destination, amount, arrival, CustomerPriority.STANDARD);
    }
    public long scheduleRandomService(Operation op, String source, String destination,
                                      BigDecimal amount, double arrival, CustomerPriority priority) {
        if (source == null) throw new IllegalArgumentException("Choose a source account.");
        String bankId = ledger.account(source).bankId();
        return scheduleRandomService(op, source, destination, amount, arrival, priority,
                banks.get(bankId).mainBranch().id());
    }
    public long scheduleRandomService(Operation op, String source, String destination,
                                      BigDecimal amount, double arrival, CustomerPriority priority, String branchId) {
        if (priority == null) throw new IllegalArgumentException("Choose a customer priority.");
        // Validate before consuming randomness, so rejected inputs do not change the scenario.
        validate(op, source, destination, amount, arrival, 1);
        requireBranchForSource(source, branchId);
        return schedule(op, source, destination, amount, arrival, exponential(config.meanService()), priority, branchId);
    }

    public long schedule(Operation op, String source, String destination, BigDecimal amount,
                         double arrival, double serviceTime) {
        return schedule(op, source, destination, amount, arrival, serviceTime, CustomerPriority.STANDARD);
    }
    public long schedule(Operation op, String source, String destination, BigDecimal amount,
                         double arrival, double serviceTime, CustomerPriority priority) {
        if (source == null) throw new IllegalArgumentException("Choose a source account.");
        String bankId = ledger.account(source).bankId();
        return schedule(op, source, destination, amount, arrival, serviceTime, priority,
                banks.get(bankId).mainBranch().id());
    }
    public long schedule(Operation op, String source, String destination, BigDecimal amount,
                         double arrival, double serviceTime, CustomerPriority priority, String branchId) {
        validate(op, source, destination, amount, arrival, serviceTime);
        if (priority == null) throw new IllegalArgumentException("Choose a customer priority.");
        return scheduleOnBranch(op, source, destination, amount, arrival, serviceTime, priority, branchId);
    }

    private long scheduleOnBranch(Operation op, String source, String destination, BigDecimal amount,
                                  double arrival, double serviceTime, CustomerPriority priority, String branchId) {
        String bankId = ledger.account(source).bankId();
        requireBranchForSource(source, branchId);
        long id = nextCustomer++;
        Customer c = new Customer(id, bankId, branchId, op, source, op == Operation.TRANSFER ? destination : null,
                Money.positive(amount), arrival, serviceTime, priority);
        customers.put(id, c);
        calendar.add(new SimulationEvent(arrival, SimulationEvent.Kind.ARRIVAL, nextSequence++, id, branchId, -1));
        return id;
    }

    private void requireBranchForSource(String source, String branchId) {
        String bankId = ledger.account(source).bankId();
        Branch branch = branches.get(branchId);
        if (branch == null || !branch.bankId().equals(bankId))
            throw new IllegalArgumentException("Choose a branch belonging to the source account's bank.");
    }

    private void validate(Operation op, String source, String destination, BigDecimal amount,
                          double arrival, double serviceTime) {
        if (op == null) throw new IllegalArgumentException("Choose a transaction type.");
        ledger.account(source);
        Money.positive(amount);
        if (!Double.isFinite(arrival) || arrival < clock)
            throw new IllegalArgumentException("Arrival must be at or after the simulation clock.");
        if (!Double.isFinite(serviceTime) || serviceTime <= 0 || serviceTime > 100_000_000)
            throw new IllegalArgumentException("Service duration must be greater than 0 and at most 100,000,000 minutes.");
        if (!Double.isFinite(arrival + serviceTime))
            throw new IllegalArgumentException("Arrival and service duration are too large.");
        if (op == Operation.TRANSFER) {
            ledger.account(destination);
            if (ledger.account(source).bankId().equals(ledger.account(destination).bankId()))
                throw new IllegalArgumentException("Choose an account at a different bank.");
        }
    }

    /** Processes exactly one event, jumping directly to its timestamp. */
    public boolean step() {
        SimulationEvent event = calendar.poll();
        if (event == null) return false;
        double elapsed = event.time() - clock;
        accrueFinancials(elapsed);
        queueArea += waitingCount() * elapsed;
        busyArea += busyCount() * elapsed;
        branches.values().forEach(branch -> branch.accumulate(elapsed));
        clock = event.time();
        Customer c = customers.get(event.customerId());
        Bank bank = banks.get(c.bankId);
        Branch branch = branches.get(event.branchId());
        if (event.kind() == SimulationEvent.Kind.ARRIVAL) {
            arrived++;
            branch.registerCustomer(c.id);
            branch.enqueue(c.id, c.priority);
            c.status = Status.QUEUED;
            c.result = "Waiting for a teller";
            startWaiting(branch);
            lastEvent = c.view().label() + " arrived at " + bank.name() + " · " + branch.name() + "; "
                    + (c.status == Status.IN_SERVICE ? "service started." : "joined the queue.");
        } else {
            settle(c);
            c.finished = clock;
            served++;
            branch.completeService(event.tellerIndex(), c.id);
            lastEvent = c.view().label() + " finished at " + bank.name() + " · " + branch.name() + ": " + c.result + ".";
            startWaiting(branch);
        }
        branches.values().forEach(Branch::observeQueue);
        banks.values().forEach(Bank::observeQueue);
        peakQueue = Math.max(peakQueue, waitingCount());
        history.add(new HistoryPoint(clock, waitingCount(), busyCount()));
        return true;
    }

    private void startWaiting(Branch branch) {
        int teller;
        while (branch.waitingCount() > 0 && (teller = branch.idleTeller()) >= 0) {
            Customer c = customers.get(branch.beginService(teller));
            c.started = clock;
            c.status = Status.IN_SERVICE;
            c.result = "At teller " + (teller + 1);
            totalWait += clock - c.arrival;
            started++;
            branch.recordStartedService(clock - c.arrival);
            calendar.add(new SimulationEvent(clock + c.serviceTime, SimulationEvent.Kind.SERVICE_COMPLETE,
                    nextSequence++, c.id, branch.id(), teller));
        }
    }

    /** Dynamic dispatch selects the operation; the engine only records the outcome. */
    private void settle(Customer c) {
        Branch branch = branches.get(c.branchId);
        ReserveAccount sourceBank = banks.get(c.bankId);
        ReserveAccount destinationBank = c.destinationId == null ? null
                : banks.get(ledger.account(c.destinationId).bankId());
        BankTransaction.Receipt receipt = c.transaction.execute(ledger, loanLedger, clock,
                new BankTransaction.BankEffects(sourceBank, destinationBank, branch));
        audit.add(new AuditEntry(c.id, clock, c.operation, c.sourceId, c.destinationId, c.amount, receipt));
        c.result = receipt.message();
        c.status = receipt.accepted() ? Status.COMPLETED : Status.REJECTED;
        if (receipt.accepted()) completed++;
        else rejected++;
        branches.get(c.branchId).recordCompletedService(c.serviceTime);
    }

    private void accrueFinancials(double elapsedMinutes) {
        if (elapsedMinutes <= 0) return;
        for (LoanLedger.Accrual accrual : loanLedger.accrue(elapsedMinutes, config.annualLoanInterestRate())) {
            Branch branch = branches.get(accrual.branchId());
            branch.recordInterestRevenue(accrual.interest());
        }
        for (Branch branch : branches.values()) {
            branch.accrueTellerCost(config.tellerCostPerHour(), elapsedMinutes);
        }
    }

    private double exponential(double mean) {
        double u;
        do { u = random.nextDouble(); } while (u == 0);
        return -mean * Math.log(u);
    }
    private int waitingCount() { return branches.values().stream().mapToInt(Branch::waitingCount).sum(); }
    private int busyCount() { return branches.values().stream().mapToInt(Branch::busyCount).sum(); }
    public double time() { return clock; }
    public boolean hasEvents() { return !calendar.isEmpty(); }
    public boolean generated() { return generated; }
    public String lastEvent() { return lastEvent; }
    public Config config() { return config; }
    public int generatedLoanRequests() { return generatedLoanRequests; }
    public List<Account> accounts() { return ledger.accounts(); }
    public List<LoanLedger.LoanView> loans() { return loanLedger.loans(); }
    public List<AuditEntry> audit() { return List.copyOf(audit); }
    public List<HistoryPoint> history() { return List.copyOf(history); }
    public void runToCompletion() { while (step()) { /* terminating event calendar */ } }
    public List<CustomerView> customers() { return customers.values().stream().map(Customer::view).toList(); }
    public List<SimulationEvent> events() { return calendar.stream().sorted().toList(); }
    public List<BranchView> branches() {
        return banks.values().stream().flatMap(bank -> bank.branches().stream())
                .map(this::branchView).toList();
    }
    public List<BankView> banks() {
        List<Account> accountSnapshot = accounts();
        return banks.values().stream().map(bank -> {
            BigDecimal deposits = accountSnapshot.stream().filter(account -> account.bankId().equals(bank.id()))
                    .map(Account::balance).reduce(Money.ZERO, BigDecimal::add);
            BigDecimal principal = loanLedger.principalForBank(bank.id());
            BigDecimal interestReceivable = loanLedger.interestForBank(bank.id());
            BigDecimal assets = bank.cashReserve().add(principal).add(interestReceivable);
            BigDecimal liabilities = deposits.add(bank.tellerCosts()).add(bank.fundingShortfall());
            return new BankView(bank.id(), bank.name(), deposits,
                bank.branches().stream().flatMap(branch -> branch.tellers().stream()).toList(),
                bank.branches().stream().flatMap(branch -> branch.waiting().stream()).toList(),
                bank.waitingCount(), bank.activeCustomerCount(), bank.transactionsProcessed(), bank.averageWait(),
                bank.averageServiceTime(), bank.cashInflows(), bank.cashOutflows(), bank.utilisation(clock),
                bank.averageQueue(clock), bank.peakQueue(), bank.cashReserve(), bank.fundingShortfall(),
                bank.branches().stream().map(Branch::loansIssued).reduce(Money.ZERO, BigDecimal::add), principal,
                interestReceivable, assets, liabilities, assets.subtract(liabilities), bank.interestRevenue(),
                bank.tellerCosts(), bank.profitLoss(), bank.branches().stream().map(this::branchView).toList());
        }).toList();
    }
    private BranchView branchView(Branch branch) {
        Bank bank = banks.get(branch.bankId());
        return new BranchView(branch.id(), bank.id(), bank.name(), branch.name(), branch.tellers(),
                branch.waiting(), branch.waitingCount(), branch.activeCustomerCount(), branch.transactionsProcessed(),
                branch.averageWait(), branch.averageServiceTime(), branch.cashInflows(), branch.cashOutflows(),
                branch.utilisation(clock), branch.averageQueue(clock), branch.peakQueue(), branch.loansIssued(),
                loanLedger.principalForBranch(branch.id()), branch.principalRepaid(), branch.interestRevenue(),
                branch.tellerCosts(), branch.profitLoss());
    }
    public Metrics metrics() {
        double[] waits = customers.values().stream().filter(c -> c.started >= 0)
                .mapToDouble(c -> c.started - c.arrival).sorted().toArray();
        double p95 = waits.length == 0 ? 0 : waits[(int) Math.ceil(waits.length * 0.95) - 1];
        double serviceLevel = waits.length == 0 ? 0 : java.util.Arrays.stream(waits).filter(w -> w <= 5).count() / (double) waits.length;
        double systemTime = customers.values().stream().filter(c -> c.finished >= 0)
                .mapToDouble(c -> c.finished - c.arrival).average().orElse(0);
        return new Metrics(clock, arrived, served, completed, rejected, waitingCount(), busyCount(), calendar.size(),
                started == 0 ? 0 : totalWait / started, clock == 0 ? 0 : queueArea / clock,
                clock == 0 ? 0 : busyArea / (clock * branches.size() * config.tellersPerBank()), ledger.total(),
                branches.values().stream().map(Branch::cashInflows).reduce(Money.ZERO, BigDecimal::add),
                branches.values().stream().map(Branch::cashOutflows).reduce(Money.ZERO, BigDecimal::add),
                p95, serviceLevel, systemTime, clock == 0 ? 0 : served * 60.0 / clock, peakQueue);
    }

    private static void positiveTime(double value, String label) {
        if (!Double.isFinite(value) || value <= 0 || value > 1_000_000)
            throw new IllegalArgumentException(label + " must be greater than 0 and at most 1,000,000 minutes.");
    }
}
