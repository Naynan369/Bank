# Bank Simulation Studio

A Java desktop app for exploring how customer demand affects bank finances and branch operations. It simulates three banks with two branches each by default, using a discrete event model.

## Run

Requirements: JDK 22+ and Maven 3.9+.

```sh
cd path/to/bank
mvn javafx:run
```

Run `mvn test` to execute the test suite. Restart `mvn javafx:run` after code or style changes; each launch begins a fresh simulation.

To prepare a runnable JAR on the computer you will use to demonstrate the project:

```sh
mvn clean package
java --enable-native-access=ALL-UNNAMED -jar target/bank-simulation-1.0.0-standalone.jar
```

The standalone JAR includes JavaFX for the platform where it was built. Java 22 or later is still required. Build it on the demonstration computer before working offline; Maven must download dependencies on the first build. In an IDE such as NetBeans, open this folder as a Maven project, select JDK 22 or later, and run the Maven goal `javafx:run`.

## Features

- Separate pages for Overview, Bank finances, Branches, Analytics, and detailed Records.
- Step, run, pause, finish, and reset the simulation; compare FIFO and priority queues.
- Generated visits include deposits, withdrawals, inter-bank transfers, and loan requests. Loan repayments can be added manually.
- Track bank-wide and branch-level deposits, loans, queues, service, cash flow, expenses, and profit/loss.
- Configure 2–8 banks, their names, 1–50 accounts per bank, branches, tellers, and generated transaction percentages; save and load scenarios.
- Compare staffing across 20 seeded workloads, with the same visits at each staffing level.
- Export the simulation report as CSV files in a ZIP archive, including transaction audit entries.

The screen code is split by task: `SimulationView` coordinates playback and pages, `ScenarioForm` owns the scenario settings, and `BankCards` renders bank and branch summaries. The engine and financial rules remain independent of JavaFX.

## Try it

1. Press **Next event** or **Run** to advance the simulation.
2. Review bank and branch results, then open **Analytics** to compare queue and service measures.
3. Use **Staffing comparison** to compare one to four tellers per branch across 20 seeds.
4. Add a loan repayment manually and review the **Loans** and **Audit trail** records.
5. Use **Export CSVs** for the simulation report. This is a manual snapshot; closing the app before exporting does not save the run.

## Default scenario

| Setting | Default |
|---|---:|
| Banks / branches / accounts | 3 / 6 / 6 |
| Tellers per branch | 1 |
| Generated customers | 36 |
| Mean arrival gap / service time | 1.8 / 8 minutes |
| Random seed | 42 |
| Opening balance per account | $1,000 |
| Loan requests | 10% chance per generated visit; $5,000–$10,000 |
| Generated mix | 30% deposits / 30% withdrawals / 30% transfers / 10% loans |
| Annual simple interest / teller cost | 5% / $25 per simulated hour |

The four operation percentages can be changed in Scenario settings and must total 100. Other transaction amounts range from $25 to $950. The observed mix varies with the seed; the report records the configured probabilities and actual loan count. The seed makes a generated workload repeatable.

Use `scenarios/baseline.properties` and `scenarios/baseline-priority.properties` to compare queue policies with the same workload and staffing. `scenarios/peak-demand.properties` is a separate stress case with more visits, faster arrivals, and two tellers per branch. `scenarios/custom-network.properties` demonstrates five named banks and a different operation mix.

Loans accrue simple interest on principal. Repayments pay interest before principal. Teller costs accrue for all staffed tellers, including idle time. Profit/loss covers only the simulated minutes; annual interest on the small generated loan book is tiny in short runs. These are teaching assumptions. The model has no empirical calibration or connection to real accounts or money.

## Project guide

See the [project report (PDF)](output/pdf/Bank-Simulation-Studio-Project-Report.pdf), [report source](docs/PROJECT-REPORT.md), [user guide](docs/USER-GUIDE.md), [OOP design reference](docs/OOP-DESIGN.md), and [submission checklist](docs/SUBMISSION-CHECKLIST.md).
