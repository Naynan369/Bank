# Bank Simulation Studio
## User Guide

This guide explains how to start a run, change its settings, inspect results, and export a report.

## 1. Requirements and launch

Install JDK 22 or later and Maven 3.9 or later. In a terminal, open the project folder and run:

    mvn javafx:run

Restart the application after code or style changes. Each launch begins a fresh simulation.

You can also build a runnable JAR with `mvn clean package` and start it with `java --enable-native-access=ALL-UNNAMED -jar target/bank-simulation-1.0.0-standalone.jar`. Build on the computer that will run it; the included JavaFX native libraries are platform-specific. To use NetBeans or a similar IDE, open the folder containing `pom.xml` as a Maven project, select JDK 22 or later, and run the Maven goal `javafx:run`. Complete one online build before an offline demonstration so Maven has downloaded its dependencies.

On a macOS desktop, the optional check `java --enable-native-access=ALL-UNNAMED -cp target/test-classes:target/bank-simulation-1.0.0-standalone.jar com.banksim.ui.UiSmokeLauncher` exercises the scenario form, page selection, a complete run, and the audit. It prints `UI_SMOKE_PASSED` when those checks succeed. It must be run with access to a display.

## 2. Start or configure a simulation

The **Scenario** panel controls the generated run. Choose a queue policy, number of banks (2–8), bank names, accounts per bank (1–50), branches per bank, tellers per branch, customer population, generated transaction percentages, average arrival gap, average service time, random seed, opening balance, annual loan rate, and teller cost per simulated hour. Select **Apply & start fresh** to create a new run using those settings. Enter bank names separated by commas; banks beyond the supplied names receive generated names.

The default run has three banks, two accounts and two branches per bank, one teller per branch, 36 generated visits, a 1.8-minute mean arrival gap, an 8-minute mean service time, a seed of 42, and $1,000 opening balance per account. The default annual loan rate is 5%; teller operating cost is $25 per teller-hour.

The seed makes a generated workload repeatable for the same settings. The default operation mix is 30% deposits, 30% withdrawals, 30% inter-bank transfers, and 10% loan requests. Change the four percentages to customize demand; they must be non-negative and total 100. The realized counts vary by seed. Loan repayments are added manually.

The baseline and baseline-priority scenario files differ only in queue policy, so they can be used for a controlled FIFO/priority comparison. The peak-demand file is a separate stress case with different staffing and demand.

## 3. Run controls

- **Run** processes events continuously. Select **Pause** to stop playback.
- **Next event** processes one arrival or service completion.
- **Finish run** processes every remaining scheduled event.
- **Reset run** restarts the current settings and clears manually added visits.
- **Speed** changes the playback interval. It does not alter simulated event times or results.

The status area shows simulation time, waiting customers, served visits, average wait, teller utilisation, progress, and the next event.

## 4. Main pages

- **Overview** gives a summary of all banks and network-level service measures.
- **Bank finances** shows bank-wide deposits, reserves, loans, assets, liabilities, equity, revenue, costs, and profit/loss.
- **Branches** shows local teller capacity, queues, service times, transaction totals, cash flows, loans, and profit/loss.
- **Analytics** contains queue analysis and a staffing comparison. The comparison repeats 20 seeds for each of one to four tellers per branch. For each seed, all staffing levels use the same generated visits and queue policy; the table shows the mean and range of waits. Manually added visits are excluded, and the active run is unchanged.
- **Records** contains Customers, Accounts, Loans, Audit trail, and Events tables. Select a customer row to inspect its visit details.

A customer's service attempt counts as served even if its transaction is rejected. The settled and rejected totals show the outcome separately.

## 5. Add a customer visit

Open **Add customer** and select the operation, service class, source or borrower account, branch, amount, and arrival delay. A transfer also requires a destination account at a different bank. Select **Add customer** to schedule the visit. Service duration is sampled from the current scenario's service-time setting.

Loan issuance credits the selected account and starts interest accrual. A repayment is taken from that account; it must be no greater than the amount due or the available account balance. Repayments settle accrued interest first, then principal.

A visit enters the active count when it arrives. It remains counted while waiting or being served and leaves the count when its service completes.

## 6. Read queue and service measures

- **Waiting** is the number of visits currently in branch queues.
- **Customers in system** includes visits waiting and visits at a teller.
- **Average wait** and the 95th-percentile wait include visits that have started service.
- **Started within five minutes** is the fraction of started visits whose queue wait was at most five minutes.
- **Average queue** is time-weighted, so long queues count for more time than brief spikes.
- **Teller utilisation** is the share of teller capacity in use over simulated time.
- **Transactions processed** includes completed service attempts, including rejected transactions.

All displayed times are simulated minutes. The model uses exponential arrival gaps and service durations.

## 7. Save and load scenario settings

Select **Save scenario** to save configuration values, including bank names, bank and account counts, and transaction percentages, as a properties file. It saves the recipe for a run, not the current simulation progress or manually added visits.

Select **Load scenario** and choose a saved properties file to apply its settings and begin a fresh run.

## 8. Export a report

Select **Export CSVs** to save the simulation report as a ZIP archive containing:

- `summary.csv` — scenario settings, financial totals, and network measures
- `banks.csv` — bank and branch measures
- `customers.csv` — visit timing, status, and outcomes
- `accounts.csv` — account balances and loan amounts
- `transaction-audit.csv` — transaction details and before-and-after balances
- `queue-history.csv` — queue and busy-teller state after each event
- `README.txt` — units and financial assumptions

The `transaction-audit.csv` file records each processed deposit, withdrawal, transfer, loan issuance or repayment with simulated time, amount, accepted/rejected status, outcome, and before-and-after balances. Loan repayments also show the principal and interest paid.

The CSV report labels a run Ready before a workload is created, Partial run while events remain scheduled, or Finished when all scheduled events have been processed. Export is a manual snapshot: the app does not automatically save run progress or receipts when it closes.

## 9. Financial assumptions

Deposits and withdrawals affect customer balances and reserve measures. Inter-bank transfers move balances and reserves between banks. Loans are modeled as assets and credited to borrower accounts. Interest is simple annual interest on principal. Teller costs accrue for every staffed teller, whether busy or idle. Profit/loss is interest revenue minus teller operating cost.

These are educational assumptions; the application does not connect to real accounts or money and does not implement a full banking or regulatory accounting system. Profit/loss covers only the simulated minutes. Annual interest on a small loan book can be just cents during a short run, while staffed teller costs accumulate throughout the run. No observed branch data is bundled to calibrate or validate the workload assumptions.
