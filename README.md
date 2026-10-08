# Bank Simulation Studio

A Java desktop Discrete Event Simulation for exploring bank finances and branch operations. It models three banks, two branches per bank by default, six accounts and an ordered event calendar. Bank reports aggregate financial and service measures from their branches; branch reports focus on queues, transactions, teller costs, cash flow and local profit/loss.

No new third-party dependencies or application plugins were added. Existing Maven build tooling and JUnit tests remain in place.

## Run

Use JDK **22 or newer** and Maven **3.9+**. The current project uses JavaFX 24.0.2.

```sh
cd /Users/samiz/bank-simulation
mvn javafx:run
```

On another computer, open the project folder before running Maven. The first build needs internet access to obtain the declared JavaFX and test dependencies. Once cached, `mvn -o javafx:run` also works offline. Open `pom.xml` as a Maven project in IntelliJ IDEA or VS Code if using an IDE.

### Automatic restart while editing

To have the app rebuild and restart after you save Java, CSS, FXML or Maven changes, run the development watcher in place of `mvn javafx:run`:

```sh
python3 dev-run.py
```

The watcher uses the existing `mvn javafx:run` command. Each restart starts a fresh simulation, so the current run state is not preserved. Press **Ctrl+C** in the terminal to stop the watcher.

```sh
mvn test
```

The main class is `com.banksim.ui.BankSimulationApp`. The recent package reorganization has been completed: imports, class visibility, test packages and the Maven entry point now agree.

## Included features

- A focused workspace with five main pages: Overview, Bank finances, Branches, Analytics and Records. Detailed customer, account, loan, audit and event tables are grouped under Records.
- Compact bank summaries on Overview, with full balance-sheet figures on Bank finances and teller/queue details on Branches.
- Run, pause, single-event stepping, playback speed, finish run and deterministic reset.
- FIFO and non-preemptive priority queues, with FIFO ordering within a priority class.
- Manual deposits, withdrawals, inter-bank transfers, loan issuance and loan repayment with a selectable service class.
- Generated workloads include loan issuance requests so ordinary runs exercise loan balances and interest income; repayments can be scheduled manually.
- Bank-level assets, liabilities, equity, deposits, loan balances, interest income, teller costs and profit/loss.
- Branch-level queues, waiting and service times, transactions, cash inflows/outflows and profit/loss.
- Simple-interest loans with repayment applied to interest before principal; editable annual interest and teller-cost assumptions.
- Exact-cent arithmetic, insufficient-funds rejection and a before/after transaction audit trail.
- Analytics: queue history, 95th-percentile wait, share starting within five minutes, throughput, peak queues and per-bank time-weighted utilisation.
- Staffing lab: compare 1–4 tellers per branch using the identical generated workload, without changing the live run.
- Save/load versioned scenario settings using ordinary `.properties` files.
- Inspect a live loan book in the **Loans** tab, including borrower account, principal, accrued interest and amount due.
- Export a snapshot as a ZIP of CSV reports: summary, customers, transaction audit, account and loan balances, queue history, and bank/branch operations and financial results.

All balances and customers are simulated. No banking service, external API or real money is connected.

## A five-minute demonstration

1. Press **Next event** to inspect arrivals and completions; use **Run / Pause** for playback.
2. Open **Analytics** to inspect the piecewise-constant queue history and branch utilisation.
3. Press **Finish run**, then inspect **Accounts** and **Audit trail** for settlements and rejected attempts.
4. Use **Add customer** to issue a loan, run its service, then schedule a repayment. Inspect outstanding principal and interest in **Loans** and bank/branch profit in **Overview** and **Branches**.
5. Open **Staffing lab** and run a comparison. This uses the active scenario's seed and settings; manual customers are excluded.
6. Choose **Load scenario** and open `scenarios/peak-demand.properties`. Compare its priority policy with FIFO using the same seed.
7. Choose **Export report** to save the current snapshot. A report exported before the run ends is explicitly labelled **Partial run**.

**Apply & start fresh** replaces the current run with the edited settings. **Reset run** restores the active seeded scenario and removes manually added customers. Set generated customers to zero for a manual-only experiment.

**Save scenario** saves active settings, not unapplied edits, manual customers or paused progress. Loading a scenario starts a new run from its opening balances. Settings are persisted; live balances and event history remain in memory until exported.

## Object-oriented design

Read [the OOP guide and class diagram](docs/OOP-DESIGN.md) for a walkthrough suitable for a project presentation.

| Concept | Concrete example |
|---|---|
| Encapsulation | Private queues/tellers in `Branch`; balance ownership in `AccountLedger` |
| Abstraction | `BankTransaction` abstract class and `QueuePolicy` interface |
| Inheritance | Deposit, withdrawal and transfer transaction subclasses |
| Polymorphism | Engine settlement invokes the common transaction contract |
| Composition | Each `Bank` owns one or more `Branch` objects; each branch owns its queue strategy |
| Immutability | Account records, snapshots, audit receipts and configuration |
| Patterns | Strategy for queue selection; Template Method for audited settlement |

```text
src/main/java/com/banksim/
  domain/model/        Account, AccountLedger, Bank, Branch, LoanLedger, Money, CustomerPriority
  domain/strategy/     QueuePolicy, FifoQueuePolicy, PriorityQueuePolicy, QueueMode
  domain/transaction/  BankTransaction and its five concrete subclasses
  engine/              SimulationEngine
  event/               SimulationEvent
  service/             ScenarioStore, ReportExporter, StaffingComparison
  ui/                  BankSimulationApp, SimulationView, AnalyticsPanel, ComparisonPanel
src/main/resources/    simulation.css
src/test/java/         domain, engine and service tests
scenarios/             baseline and peak-demand examples
```

## Simulation assumptions

| Parameter | Default |
|---|---:|
| Banks / branches / accounts | 3 / 6 / 6 by default |
| Branches per bank | 2, adjustable from 1 to 4 |
| Tellers per branch | 1, adjustable to 4 |
| Generated customers | 36, adjustable from 0 to 500 |
| Mean network arrival gap | 1.8 simulated minutes |
| Mean service duration | 8 simulated minutes |
| Random seed | 42 |
| Opening balance per account | $1,000 |
| Queue discipline | FIFO |
| Annual simple loan interest | 5% |
| Teller operating cost | $25 per teller per simulated hour |
| Generated loan requests | 10% of visits |
| Generated loan principal | $5,000–$10,000 in $500 steps |

Interarrival gaps and service durations are exponential: `duration = −mean × ln(U)`, where `0 < U < 1`. Generated visits choose accounts uniformly. Ten percent request a loan; the remaining visits are split evenly between deposits, withdrawals and transfers. Loan principals are $5,000–$10,000 in $500 increments. The other operation amounts are $25–$950 in increments of $25. Transfers select an account at another bank.

Every fifth generated customer has priority. This label is assigned in both queue modes without consuming random values, so comparing policies or teller counts preserves the same generated arrivals, transaction requests and service durations. These are teaching assumptions, not observations from an actual bank.

The clock jumps directly to each event. Completion precedes arrival at an equal timestamp; sequence numbers break remaining ties. Arrivals join the source bank's queue. An idle teller starts the next waiting customer and schedules its completion. Settlement occurs at completion, after checking the then-current balance. Rejected transactions still consume their sampled service time.

Generated visits can issue loans; manual loan issue and repayment are also available. Repayments remain manual so each repayment can be matched to an existing loan and checked against the borrower's balance. One active loan facility is tracked per account; additional borrowing is issued at the facility's originating branch. Interest is simple annual interest on principal, accrued as simulated time advances. Repayments can be handled at any branch in the borrower's bank and apply interest before principal. A repayment larger than the amount due or an account's available balance is rejected without changing either balance.

Deposits and withdrawals change both customer deposits and bank reserves. Inter-bank transfers move reserves between banks at settlement, without a second teller or clearing delay. Loan issuance credits the customer's deposit and adds an equal loan asset. Loan repayment reduces the deposit liability and loan asset by the paid amount. Teller costs accrue for every staffed teller, including idle tellers, at the configured hourly rate. The default rate is $25 per teller-hour; the annual loan rate defaults to 5%. Both are editable in the scenario panel and saved with scenario files.

Bank assets include cash reserves, outstanding loan principal and accrued interest receivable. Liabilities include customer deposits, accrued teller costs and reserve funding shortfall. Equity is assets minus liabilities. Revenue consists of accrued loan interest; no transaction fees are charged. Profit/loss is interest revenue accrued minus teller costs accrued. A negative reserve is shown as a funding liability to keep the balance sheet consistent. Branch profit/loss attributes loan interest to the branch that originated the loan and teller costs to the branch that staffs the teller. These are focused teaching assumptions rather than a complete bank accounting or regulatory model. The model is single-threaded and in-memory. Priority can delay standard customers; it does not interrupt service in progress. Changing playback speed never changes the simulation result.

## Metrics and reports

- Average wait and nearest-rank P95 wait include customers who have **started** service.
- “Started within 5 min” is the fraction of those customers whose wait is at most five minutes.
- Average time in system includes **served** customers, including rejected attempts.
- Utilisation integrates busy tellers over time and divides by elapsed time × available tellers.
- Average queue integrates waiting customers over time. Peak queue records the largest post-event waiting count.
- Throughput is served customers per simulated hour.
- Queue charts show step changes, with no invented interpolation between event times.
- Interest revenue accrues on principal only using the annual simple rate and simulated elapsed time. Loan payments settle accrued interest before principal.
- Teller operating costs accrue for each staffed teller during each elapsed simulation interval. Branch profit/loss is interest revenue attributed to its originated loans minus that branch's teller costs.
- Bank balance sheets aggregate cash reserves, loan principal, accrued interest, deposits, accrued teller costs and any reserve funding shortfall. Equity is assets less liabilities.
- No confidence intervals or claims of statistical significance are made: the staffing lab is a controlled single-seed comparison.

The exported audit includes source and destination balances before and after every completed attempt, plus principal and interest amounts for loan repayments. Accounts and banks report outstanding loan details and financial measures. CSV fields are quoted and formula-like text is neutralized for spreadsheet use.

## Validation

Existing automated tests cover transaction outcomes, event ordering, priority queues, scenario round trips, staffing comparisons and report export. Loan accounting has been added to the project model and compile-checked, but it does not yet have dedicated automated test cases.

Desktop rendering requires access to a graphical session. If launching from an isolated command environment cannot detect a screen, run `mvn javafx:run` in your normal desktop Terminal.
