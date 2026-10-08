# Bank Simulation Studio

A Java desktop app for exploring how customer demand affects bank finances and branch operations. It simulates three banks with two branches each by default, using a discrete event model.

## Run

Requirements: JDK 22+ and Maven 3.9+.

```sh
cd /Users/samiz/bank
mvn javafx:run
```

For automatic restart after code or style changes, run `python3 dev-run.py`. Each restart begins a fresh simulation. Run `mvn test` to execute the test suite.

## Features

- Separate pages for Overview, Bank finances, Branches, Analytics, and detailed Records.
- Step, run, pause, finish, and reset the simulation; compare FIFO and priority queues.
- Generated visits include deposits, withdrawals, inter-bank transfers, and loan requests. Loan repayments can be added manually.
- Track bank-wide and branch-level deposits, loans, queues, service, cash flow, expenses, and profit/loss.
- Compare staffing levels with the same seeded workload; save and load scenarios.
- Export a run snapshot as CSV reports in a ZIP file.

## Try it

1. Press **Next event** or **Run** to advance the simulation.
2. Review bank and branch results, then open **Analytics** to compare queue and service measures.
3. Use **Staffing lab** to compare one to four tellers per branch.
4. Add a loan repayment manually and review the **Loans** and **Audit trail** records.
5. Export the results with **Export report**.

## Default scenario

| Setting | Default |
|---|---:|
| Banks / branches / accounts | 3 / 6 / 6 |
| Tellers per branch | 1 |
| Generated customers | 36 |
| Mean arrival gap / service time | 1.8 / 8 minutes |
| Random seed | 42 |
| Opening balance per account | $1,000 |
| Loan requests | 10% of visits; $5,000–$10,000 |
| Annual simple interest / teller cost | 5% / $25 per simulated hour |

Other generated visits are split evenly between deposits, withdrawals, and transfers. Their amounts range from $25 to $950. The seed makes the generated workload repeatable.

Loans accrue simple interest on principal. Repayments pay interest before principal. Teller costs accrue for all staffed tellers, including idle time. These are teaching assumptions; this is not a complete banking or regulatory model, and it does not connect to real accounts or money.

## Project guide

See [the OOP guide and class diagram](docs/OOP-DESIGN.md) for the domain model, simulation flow, accounting rules, and extension points.
