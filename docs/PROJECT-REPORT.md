# Bank Simulation Studio
## Object-Oriented Design and Implementation Report

**Course:** Object-Oriented Programming\
**Prepared:** 9 October 2026\
**Updated:** 3 November 2026

## Abstract

Bank Simulation Studio is a Java desktop simulation for exploring how customer arrivals and transaction choices affect service at bank branches and the financial results of the banks that own them. A simulated visit requests a deposit, withdrawal, transfer, loan, or repayment; a teller serves the request; and the simulation records the waiting time and financial effect. The default setup contains three banks, each with two branches and two customer accounts. Bank names and counts, staffing, queue rules, generated transaction percentages, loan interest, teller cost, and the random seed can be changed in the scenario settings.

This report explains how events are scheduled, where account and loan rules are applied, and how the bank, branch, and network measures are calculated. It describes the object-oriented design with source excerpts, makes the model’s accounting assumptions explicit, and distinguishes automated checks from validation against observed bank operations.

## Contents

1. [Introduction and purpose](#introduction-and-purpose)
2. [Scope and assumptions](#scope-and-assumptions)
3. [Technology and execution](#technology-and-execution)
4. [How the application is organized](#how-the-application-is-organized)
5. [Object-oriented design in practice](#object-oriented-design-in-practice)
   - [Modularity](#modularity)
   - [Hierarchy](#hierarchy)
   - [Reuse](#reuse)
   - [Encapsulation](#encapsulation)
   - [Subtyping](#subtyping)
   - [Information hiding](#information-hiding)
   - [Abstraction](#abstraction)
   - [Inheritance](#inheritance)
   - [Polymorphism](#polymorphism)
   - [Composition](#composition)
   - [Exception handling](#exception-handling)
   - [Extensibility and customization](#extensibility-and-customization)
6. [How a simulation run works](#how-a-simulation-run-works)
7. [How to read the results](#how-to-read-the-results)
8. [Testing and evidence](#testing-and-evidence)
9. [Limitations and planned improvements](#limitations-and-planned-improvements)
10. [Conclusion](#conclusion)

## 1. Introduction and purpose

The project is designed to answer two related questions: how is each bank performing financially, and how well is each branch serving customers? The bank view summarizes results across its branches. The branch view shows the service details that can be hidden by a bank-wide total. For example, a bank may report an overall profit while one branch has long queues, or a branch may serve customers quickly while its bank earns too little interest to cover teller costs. Looking at both levels gives a more complete reading of the same run.

The simulation is event-driven. Instead of advancing the clock minute by minute, the engine moves directly to the next scheduled arrival or service completion. This avoids processing empty time and makes it practical to compare scenarios. I chose this approach because it keeps the same workload and event order available when testing changes to staffing or queue rules.

The model follows the organization of the bank itself. A Bank owns its Branch objects; each branch manages its tellers, waiting line, queue rule, and local measures. All financial operations use a shared transaction workflow, while each operation applies its own accounting rule. These relationships provide practical examples of composition, abstraction, encapsulation, inheritance, subtyping, and polymorphism.

## 2. Scope and assumptions

The default scenario creates three banks. Each bank starts with two branches and two customer accounts. Scenario settings allow two to eight banks with editable names, one to fifty accounts per bank, one to four branches per bank, and one to four tellers per branch. The first four bank IDs remain stable for the sample scenarios; additional banks receive generated IDs. Account holders beyond the first two receive placeholder names. Visits are assigned round-robin to branches within the account holder’s bank.

A standard run generates 36 visits. The time between arrivals and the length of each service are sampled from exponential distributions, so the workload varies rather than repeating at fixed intervals. A random seed fixes the generated sequence; when the other settings are unchanged, the same seed makes a run reproducible. The default operation mix is 30% deposits, 30% withdrawals, 30% inter-bank transfers, and 10% loan requests. The four percentages are editable and must total 100; realized counts vary by seed. Loan repayments are entered manually so the operator can select the borrower and amount.

The financial rules are intentionally limited so each result can be traced to a specific assumption:

- Account balances use decimal arithmetic and are limited to two decimal places (cent precision).
- Loans accrue simple annual interest on outstanding principal at an editable default rate of 5%. Interest is based on simulated elapsed time.
- The loan amount is deposited into the borrower’s account. One loan facility is tracked per account; an additional borrowing must be requested through the branch that issued the existing loan.
- A repayment pays unpaid accrued interest first. Any remaining amount reduces the loan principal.
- Teller costs default to $25 per teller per simulated hour. Costs accrue for staffed tellers whether they are serving customers or idle.
- Revenue consists only of accrued loan interest; the model does not charge transaction fees.
- Profit/loss covers only the simulated minutes. Annual interest on a small loan book is tiny during a short run, while teller costs accrue for all staffed tellers.
- Deposits, withdrawals, and inter-bank transfers affect bank reserve measures. If modeled reserves fall short, the shortfall is recorded as a funding liability.
- This is a teaching model, not a complete banking, regulatory, or accounting system. It uses simulated accounts and money only.

## 3. Technology and execution

The desktop application targets Java 22, and JavaFX Controls 24.0.2 provides the interface. Maven compiles and launches the application; the Shade plugin builds a platform-specific runnable JAR through a separate Java launcher class. JUnit Jupiter 5.10.2 is used by the automated tests. The model relies on standard Java collections, decimal arithmetic, seeded random generation, local file APIs, and ZIP streams.

The project runs locally and does not require a database or remote service. Scenario settings are saved in a properties file. The desktop application exports the simulation report as a ZIP archive of CSV files for spreadsheet analysis. The transaction audit is one of those CSV files. Export is not an automatic save of the current run.

To start the application, use Maven’s JavaFX run target. The tests use Maven’s test target. A packaged JAR can be built with Maven’s package target and launched on the same platform using Java 22 or later. The user guide gives the exact commands and IDE steps. No separate application script is required.

## 4. How the application is organized

### 4.1 Monetary values and accounts

Money amounts use BigDecimal, which avoids the rounding behavior that can occur with binary floating-point numbers. The Money utility applies the same checks to every financial operation: an account balance cannot be negative, a transaction amount must be positive, and amounts are limited to two decimal places.

Account is an immutable record containing an account ID, bank ID, owner name, and balance. Immutable means the record itself cannot be edited after creation. When a transaction changes a balance, the ledger stores a replacement Account value. This keeps account updates within the ledger, where validation can be applied consistently.

### 4.2 Account and loan ledgers

AccountLedger owns the accounts and is the only class that changes their stored balances. It validates account IDs and processes deposits, withdrawals, and transfers between banks. If a withdrawal exceeds the available balance, it returns a rejected transaction result and leaves the account unchanged. The interface receives a copy of the account list, so it can display account information without changing the ledger’s internal map.

LoanLedger separately stores each borrower’s outstanding principal and unpaid interest. Interest is simple interest calculated from the principal and the elapsed simulated time. The loan remains associated with the branch that issued it, so interest revenue can be included in the appropriate branch results. A repayment first pays accrued interest and then reduces principal; once both reach zero, the loan record is removed. Keeping these rules in LoanLedger lets the interface request an operation without performing accounting itself.

### 4.3 Transactions

A visit’s financial operation is represented by a BankTransaction subtype, such as a deposit, withdrawal, transfer, loan issue, or repayment. The shared execution method records the balances before and after posting and returns a receipt. The subtype supplies the operation-specific account or loan rule and records accepted bank and branch effects. Thus the engine does not select reserve or branch posting logic through an operation switch.

### 4.4 Branches and banks

Branch represents one service location. It tracks whether each teller is available, the visits waiting for service, the selected queue policy, and local service and financial measures. The active-customer figure counts visits that have arrived but have not finished service. It is therefore a count of active visits, not unique account holders: two visits from the same holder count twice while both are in the branch.

Bank owns a collection of branches and combines their measures for the bank-level view. When a bank is created, it checks that each branch names that bank as its owner and that branch IDs are unique. `Bank` also implements the `BranchNetwork` and `ReserveAccount` interfaces: it rotates generated visits through its branch role, while settlement uses its reserve role. This is a concrete multiple-interface type rather than an unused marker interface.

### 4.5 Events and the simulation engine

A SimulationEvent represents something that happens at a particular simulated time, such as a customer arriving or a teller finishing service. The event calendar holds future events in time order. If an arrival and a service completion have the same timestamp, the completion is processed first. A sequence number resolves any remaining tie so the event order is repeatable.

SimulationEngine builds the banks and ledgers, creates visits from the seeded workload, and advances the event calendar. At service completion, it asks the transaction object to post and record its accepted effects on the relevant bank and branch, then schedules any next event needed for the waiting line. The engine publishes read-only results for the interface. Because it does not depend on JavaFX, the same simulation logic can run independently of the screens.

### 4.6 Interface and services

BankSimulationApp starts the desktop application. SimulationView coordinates playback and the main pages. ScenarioForm owns the scenario controls and converts their values into a validated configuration; BankCards renders bank and branch summaries. AnalyticsPanel presents queue measures, and ComparisonPanel reruns a workload with different teller counts so staffing choices can be compared.

ScenarioStore saves scenario settings, including bank names and operation percentages, but not a paused simulation or visits added manually during a run. ReportExporter creates the simulation report as a ZIP archive with summary, customer, audit, account, queue-history, and bank/branch CSV files; its summary records the configured operation mix and the observed loan count and share. The audit CSV contains one entry per processed transaction attempt, including accepted and rejected outcomes. StaffingComparison repeats twenty seeds for each teller count, using matched generated visits within each seed and reporting the spread of outcomes. These tasks live in service classes, separate from the rules that govern banks and branches.

## 5. Object-oriented design in practice

### 5.1 Modularity

The source code is grouped into packages by responsibility: ui for screens, engine for the simulation, domain packages for banks and financial rules, event for scheduled occurrences, and service for file and comparison tasks. For example, AccountLedger validates account changes, while ReportExporter builds the CSV archive. Changing an export format does not require a change to account rules. The excerpt shows how the exporter adds its CSV files.

```java
addEntry(zip, "summary.csv", summary(engine));
addEntry(zip, "customers.csv", customers(engine));
addEntry(zip, "transaction-audit.csv", audit(engine));
```


### 5.2 Hierarchy

There are two related hierarchies in the model. The business hierarchy is Bank to Branch: each branch belongs to one bank. The transaction hierarchy groups specific operations under the shared BankTransaction type. Bank checks its branch collection during construction, so the ownership rule is enforced rather than left to the interface or scenario setup.

```java
for (Branch branch : this.branches) {
    Objects.requireNonNull(branch);
    if (!id.equals(branch.bankId()))
        throw new IllegalArgumentException("Every branch must belong to this bank.");
    if (!branchIds.add(branch.id()))
        throw new IllegalArgumentException("Branch IDs must be unique within a bank.");
}
```


### 5.3 Reuse

Reuse means writing common behavior once and applying it in several places. BankTransaction provides the execution and receipt workflow shared by deposits, withdrawals, transfers, and loans. Money centralizes amount validation. QueuePolicy lets a Branch use either first-in, first-out ordering or priority ordering through the same interface. These shared pieces reduce duplicated rules and make the behavior easier to change consistently.

```java
public final Receipt execute(AccountLedger ledger) {
    return execute(ledger, null, null, 0);
}
```


### 5.4 Encapsulation

Encapsulation places state and the operations that change it behind a class boundary. AccountLedger and LoanLedger control account and loan changes; Branch controls queue operations. Other classes request a deposit, repayment, or queue action rather than editing the stored balance or queue directly. For example, the ledger checks funds before replacing an account, so a rejected withdrawal cannot leave behind a partial update.

```java
public boolean withdraw(String id, BigDecimal amount) {
    Account account = account(id);
    amount = Money.positive(amount);
    if (account.balance().compareTo(amount) < 0) return false;
    accounts.put(id, account.withBalance(account.balance().subtract(amount)));
    return true;
}
```


### 5.5 Subtyping

Subtyping allows a specific type to be used wherever its more general type is expected. The engine accepts a BankTransaction, so it can process a DepositTransaction or another transaction subtype through the same call. Branch depends on the QueuePolicy interface, so a FIFO or priority policy can be selected without changing how the branch serves customers. `Bank` has two interface types: `BranchNetwork` for routing and `ReserveAccount` for settlement. The engine uses those interface types at the corresponding call sites.

```java
public interface QueuePolicy {
    record Ticket(long customerId, CustomerPriority priority, long sequence) {}
    Comparator<Ticket> ordering();
}
```

```java
public final class Bank implements BranchNetwork, ReserveAccount {
```

### 5.6 Information hiding

Information hiding means that other parts of the program do not need to know how a class stores its data. The account map, waiting queue, teller state, and loan records remain private to their owners. A screen receives a copied account list or an immutable result object, not the mutable storage itself. This allows the internal representation to change without requiring every caller to change with it.

```java
private final Map<String, Account> accounts = new LinkedHashMap<>();
public List<Account> accounts() { return List.copyOf(accounts.values()); }
```


### 5.7 Abstraction

Abstraction describes what an object offers while leaving its internal details to a concrete implementation. BankTransaction defines the shared execution lifecycle, but each transaction supplies its own posting behavior. QueuePolicy defines the ordering operation, while FifoQueuePolicy and the priority policy decide how that order is calculated. The engine and branch can use these contracts without knowing the internal steps of every implementation.

```java
protected abstract Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time);
```


### 5.8 Inheritance

Inheritance lets a specialized class reuse behavior from a more general class. DepositTransaction inherits the shared execution flow from BankTransaction and implements the deposit-specific posting method. Withdrawal, transfer, and loan operations follow the same pattern. BankTransaction is sealed, so the supported transaction subtypes are listed explicitly in the source.

```java
public final class DepositTransaction extends BankTransaction {
    public DepositTransaction(String source, BigDecimal amount) {
        super(source, null, amount);
    }

    @Override
    protected Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time) {
        ledger.deposit(sourceId(), amount());
        return Posting.result(true);
    }
}
```


### 5.9 Polymorphism

Polymorphism means that one operation can apply to values of more than one type. The project uses four forms, which have different purposes. Inclusion polymorphism supplies the transaction behavior that affects the simulation; the other forms make call sites and reusable helpers clearer. The terms follow Cardelli and Wegner's classification, listed in the references.

#### 5.9.1 Inclusion polymorphism

`Customer.transaction` has the shared `BankTransaction` type, but its runtime object may be a deposit, withdrawal, transfer, loan issuance, or repayment. At service completion, the engine calls `execute`; that final method validates the bank and branch roles, calls the subtype's overridden `post` method, then calls the subtype's accepted bank and branch effects before returning a receipt. The same engine code can therefore settle different operations and record the audit after those effects complete. `Branch` also accepts the `QueuePolicy` interface, allowing either FIFO or priority ordering without changing its queue code.

```java
BankTransaction.Receipt receipt = c.transaction.execute(ledger, loanLedger, clock,
        new BankTransaction.BankEffects(sourceBank, destinationBank, branch));
```

#### 5.9.2 Overloading

`SimulationEngine.schedule` has overloads for a standard-priority visit, a visit with an explicit priority, and one with an explicit branch. The caller selects the detail it needs; the shorter method delegates to the fuller one. The compiler chooses the overload from the argument types and count.

```java
return schedule(op, source, destination, amount, arrival, serviceTime, CustomerPriority.STANDARD);
```

#### 5.9.3 Parametric polymorphism

The UI's generic `column` method works for customer, account, loan, event, and audit tables. Its type parameter `T` keeps each table's row and value function consistent without duplicating column-building code. The event calendar also uses a `PriorityQueue<SimulationEvent>` so it accepts only simulation events.

```java
TableColumn<T, String> column = new TableColumn<>(title);
```

#### 5.9.4 Coercion

Java widens the integer `served` count to a floating-point value in the throughput calculation because it is multiplied by `60.0`. This allows a fractional visits-per-hour result. Numeric coercion is supplied by Java's type system; it does not choose a transaction subtype or change queue behavior.

```java
clock == 0 ? 0 : served * 60.0 / clock
```


### 5.10 Composition

Composition models a whole-part relationship in which one object owns the objects that make up its state. SimulationEngine creates branches and groups them into banks. Each Branch in turn owns its teller state, queue, statistics, and queue policy. This ownership structure matches the domain: branch activity belongs to a branch, and the bank aggregates the results of its branches.

```java
bankBranches.add(new Branch(branchId, id, branchName, config.tellersPerBank(),
        config.queueMode().createPolicy()));
Bank bank = new Bank(id, name, bankBranches);
banks.put(id, bank);
```


### 5.11 Exception handling

Exception handling separates invalid use of the program from an expected business outcome. Invalid configuration or transaction arguments raise IllegalArgumentException, while an impossible event sequence raises IllegalStateException. Insufficient funds is different: it is a valid outcome of a withdrawal request, so the transaction returns a rejection receipt and leaves the account unchanged.

If a saved scenario is incomplete or malformed, ScenarioStore converts the parsing problem into an IOException with a useful message and preserves the original cause. The caller can therefore respond appropriately to a rejected transaction or a file-loading failure.

### 5.12 Extensibility and customization

The scenario form changes the number and names of banks, accounts, branches, tellers, and generated visits. It also changes the percentages of deposits, withdrawals, transfers and loan requests, plus the seed, mean arrival and service times, queue rule, opening balance, loan rate, and teller cost. These are run-time customizations: the operator can save them as a scenario and run the same model again. Manual visits add a selected transaction, account, branch, amount, priority, and arrival delay without changing Java code.

The queue policy is an extension point: a new `QueuePolicy` implementation can define a new ordering rule, then `QueueMode` and the form can expose it. A new financial operation needs a `BankTransaction` subtype with account or loan posting and accepted bank effects, plus updates to the engine's operation mapping and the interface. Those are deliberate code changes because the sealed transaction hierarchy and operation enum list supported behavior explicitly. The UI can configure bank names and the generated operation mix, but it does not load arbitrary Java rule classes at run time.


## 6. How a simulation run works

The following class diagram shows the central relationships.

![Principal domain relationships](assets/report/diagrams/class-diagram.png){width=100%}

Consider a visit that requests a deposit. On arrival, the branch records the visit and checks for an available teller. If every teller is busy, the visit joins the selected queue; when a teller becomes free, the visit starts service and its waiting time is recorded. At service completion, the engine executes the deposit, updates the account and branch measures, records the receipt, and removes the visit from the active list. A rejected withdrawal follows the same service path, but its receipt records that the account balance did not change.

The event calendar coordinates these steps. The engine processes whichever arrival or service completion is next, updates the relevant branch, and schedules any follow-up event. Posting at service completion means that a transaction waiting in line has not changed the account balance yet.

`generateCustomers` samples exponential arrival gaps and service durations using a seeded random generator. Each visit creates an arrival event in a `PriorityQueue<SimulationEvent>`. `step` removes the earliest event, advances the simulated clock, and processes either an arrival or a service completion. Starting teller service schedules a completion event, so events create later events. At equal times, completion precedes arrival; a sequence number makes the remaining order repeatable. The central calendar coordinates time, while branches own their queues and tellers and transaction objects apply the financial rules.

An accepted inter-bank transfer also makes two domain objects interact directly: `TransferTransaction` asks the source bank to call `transferReservesTo(destinationBank, amount)`, which reduces its modeled reserve and increases the destination bank's reserve. The account ledger separately moves the customer balances. Before posting, `execute` checks that the source bank owns the selected branch, that both accounts match their reserve banks, and that the destination is a different bank. The reserve role is sealed to the final `Bank` class, so callers cannot supply an arbitrary handler that fails after account balances change. The test suite checks reserve conservation and that invalid settlement roles leave account balances and reserves unchanged.

```java
sourceBank.transferReservesTo(destinationBank, amount());
```

![Event processing and transaction settlement](assets/report/diagrams/sequence-diagram.png){width=100%}

The simulation clock jumps from one event timestamp to the next instead of advancing one minute at a time. Playback speed controls how quickly the interface animates those events in real time. Changing playback speed does not change simulated time, the generated workload, or the order in which events are processed.

## 7. How to read the results

The results should be read at the bank and branch levels. A network summary is also shown for service comparison, but it is calculated from branch activity and is not a separate ownership level.

### 7.1 Bank level: financial position and overall performance

The bank view combines the results of its branches. It answers questions such as whether deposits and reserve funds are sufficient for the modeled activity, how much loan principal remains outstanding, and whether interest revenue covers teller costs.

- **Deposits and reserves:** customer deposits represent money the bank owes to account holders. Cash reserves show funds available in the model; a reserve shortfall is recorded as a funding liability.
- **Loans:** principal is the amount still owed by borrowers. Accrued interest is shown separately as interest receivable.
- **Assets, liabilities, and equity:** modeled assets are cash reserves, outstanding loan principal, and accrued interest receivable. Liabilities are customer deposits, teller costs payable, and any reserve funding shortfall. Equity is assets minus liabilities.
- **Revenue and costs:** revenue is loan interest accrued during the run. Teller cost is based on the configured hourly rate and the simulated time for which tellers are staffed. Profit or loss is interest revenue minus teller costs.

These definitions make the report internally consistent, but they are simplified teaching rules. They do not include other bank expenses, income sources, regulatory capital rules, or a complete accounting treatment.

### 7.2 Branch level: customer service and local activity

The branch view shows how customers experience service and where transactions occur. It can expose operational differences that disappear in the bank totals.

- **Queue size** is the number of visits waiting at a point in time. Average and peak queue measures describe typical and busiest conditions during the run.
- **Wait time** is the elapsed simulated time from a visit’s arrival until service begins. Visits still waiting at the end have no completed wait-to-service measure.
- **Teller utilisation** is the proportion of available teller time spent serving customers. It is time-weighted, so a short busy period and a long busy period contribute according to their duration.
- **Service attempts and transactions** show completed teller visits. A rejected withdrawal still counts as a service attempt because the teller spent time processing it; the rejection is reported separately from a transaction that changed an account balance.
- **Cash flows and branch result** show deposits, withdrawals, loan activity, interest revenue, teller costs, and the branch’s modeled profit or loss. Inter-bank reserve movements are summarized at bank level.

The active-customer measure counts visits currently waiting or in service. It does not count unique account holders over the full run.

### 7.3 Network level: comparing service across branches

The network summary combines branch service outcomes to make whole-simulation comparisons easier. It includes arrivals, completed service attempts, settled and rejected transactions, customers waiting, busy tellers, average and 95th-percentile wait, the share of started visits served within five simulated minutes, time-weighted queue size and teller utilisation, throughput, and peak queue. The 95th-percentile wait is the point at or below which 95 percent of measured waits fall.

### 7.4 Reading the measures together

No single measure explains performance on its own. A high average wait together with high teller utilisation can indicate that branch capacity is tight; a staffing comparison with matched workloads can show whether adding a teller improves service. A high wait alongside low average utilisation may mean that arrivals come in bursts, so peak queue and the timing of events should also be inspected. At the bank level, teller costs greater than accrued loan interest produce a modeled operating loss, even if customer service is fast. The result describes the simulated period rather than annual bank profitability.

The seed makes a particular workload reproducible, but one workload is not enough to establish a general result. The staffing comparison now repeats twenty seeds and displays the mean and range of service outcomes. This helps distinguish a consistent staffing effect from variation in the generated arrivals. The range is descriptive, not a confidence interval; bank finances and other demand assumptions still require separate sensitivity checks.

## 8. Testing and evidence

The existing JUnit suite covers several parts of the application:

- Transaction tests check exact balances, rejected transfers, invalid amounts, settlement-role validation, reserve conservation, and immutable account snapshots.
- Engine tests check event ordering, queueing, concurrent service by multiple tellers, account conservation including loan proceeds, configurable network size and names, operation mix, repeatability, invalid requests, and empty runs.
- Advanced simulation tests check FIFO and priority queues, queue analytics, consistent seeded workloads, and that rejected branch requests preserve the seed and customer IDs.
- Loan tests check issuance, simple-interest accrual, interest-first repayment, branch ownership, rejected requests, and balance-sheet effects.
- Service tests check saving and reloading scenarios including custom names and operation mix, matched queue-policy presets, isolated multi-seed comparisons, ZIP report contents, ready/partial/finished labels, and CSV quoting.
- A bank interaction test checks that an inter-bank reserve transfer conserves the two banks' combined reserves.

The automated tests verify implementation behavior against controlled examples. A standalone desktop smoke launcher also changes scenario settings, visits the main JavaFX pages, completes a run, and checks that an audit was created. This is a programmatic UI check, not a full human usability review. None of these tests establishes that exponential arrivals, a selected operation mix, or the simplified financial model match an observed bank. No empirical dataset is bundled for calibration or external validation.

## 9. Limitations and planned improvements

The model makes several simplifying assumptions so the simulation remains small enough to inspect. The scenario controls bank names and counts, while generated bank IDs after the first four and additional account-holder names are placeholders. Customer identities are not persisted across visits: each generated visit is treated as a simulation customer, and the linked account supplies the displayed holder name. As a result, the active-customer figure is a count of visits waiting or being served, not a count of distinct people across the full run.

SimulationEngine still generates visits, processes events, accrues interest, and calculates measures. Banks now rotate generated visits across their own branches. The engine delegates operation-specific settlement effects to transaction subtypes, but the account ledger remains a central authority for account balances so a cross-bank debit and credit can be validated together. SimulationView still assembles pages and actions, although scenario controls and bank cards have their own classes. Further separation may help as the model grows. A new financial operation still needs to be added as a permitted BankTransaction subtype and to the engine's operation mapping. A new reserve account implementation would require a deliberate change to the sealed reserve interface and settlement safety rules.

The practical next steps need observed branch data: fit arrival rates and service durations by operation and time of day, validate predicted waits against held-out observations, and model abandonment, teller breaks, and longer-term loan behavior when those outcomes matter. `docs/VALIDATION-PLAN.md` specifies the required anonymous observations and a held-out comparison procedure; the project does not claim that this has been performed. Workload generation and report calculations could also be separated from the event engine. The multi-seed comparison runs on a background worker so larger experiments do not block the interface.

## 10. Conclusion

Bank Simulation Studio brings together bank-level financial summaries and branch-level service measures in one discrete-event model. Branch results show where service pressure occurs, while bank results show the combined financial effect. The project also demonstrates transaction types, branch ownership, and the course’s main object-oriented concepts. The automated suite now covers the loan rules and controlled multi-seed experiments. External calibration and validation are the main remaining steps before using outputs for real operational decisions.

## References

- A. Gupta, [Writing a Discrete Event Simulation](https://users.cs.northwestern.edu/~agupta/_projects/networking/QueueSimulation/mm1.html), especially its event calendar, randomness, and queue interaction lessons.
- L. Cardelli and P. Wegner, [On Understanding Types, Data Abstraction, and Polymorphism](https://lucacardelli.name/Papers/OnUnderstanding.A4.pdf), *ACM Computing Surveys* 17(4), 1985.
