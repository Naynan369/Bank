# Object-oriented design

The simulation separates its desktop interface, discrete-event engine, services and financial/operational domain model. JavaFX renders snapshots and accepts commands; the domain owns queue and accounting rules.

## OOP concepts in the project

| Concept | Implementation | Purpose |
|---|---|---|
| Encapsulation | `Branch`, `AccountLedger`, `LoanLedger` and `Bank` keep their collections and financial state private. | Callers use validated domain methods instead of modifying balances, queues or loans directly. |
| Abstraction | `BankTransaction` and `QueuePolicy` define transaction and queue contracts. | The engine can coordinate different transaction and queue implementations consistently. |
| Multiple interface types | `Bank` implements both `BranchNetwork` and `ReserveAccount`. | The bank routes generated visits across its branches and settles reserve movements through separate roles. |
| Inheritance | Deposit, withdrawal, transfer, loan issuance and loan repayment classes extend `BankTransaction`. | Shared request validation and receipt capture stay in one place; each subtype implements its settlement rule. |
| Runtime polymorphism | Each customer stores a `BankTransaction`; settlement calls `execute()` through the shared type. | The selected subtype determines account posting and accepted bank and branch effects within the shared execution path. |
| Composition | A `Bank` owns one or more `Branch` objects. A branch owns teller capacity, its queue and a queue policy. The engine owns the account and loan ledgers. | Organization-wide summaries aggregate branch activity while each branch retains its operational performance. |
| Immutable value objects | `Account`, configuration and customer, bank, branch, loan and audit views use records. | A displayed snapshot cannot mutate the running model. |
| Strategy pattern | `FifoQueuePolicy` and `PriorityQueuePolicy` implement `QueuePolicy`. | Queue order changes without changing branch service code. |
| Template Method | Final `BankTransaction.execute()` captures before/after balances and invokes a subtype's posting method. | Every settlement follows the same audit path; loan receipts also record the interest/principal split. |

## Layered structure

- `ui`: JavaFX screens, controls, tables, cards and charts.
- `engine`: event calendar, routing, simulation clock, customer lifecycle and immutable snapshots.
- `domain/model`: banks, branches, accounts, deposit ledger, loan ledger and money rules.
- `domain/transaction`: polymorphic deposit, withdrawal, transfer and loan operations.
- `domain/strategy`: FIFO and priority queue policies.
- `service`: scenario persistence, report export and staffing comparisons.
- `event`: timestamped arrival and service-completion events.

The simulation engine contains no JavaFX dependency. File access stays in services, and no real banking service or money is connected.

The engine owns the simulated clock and event calendar. Domain objects still perform their own work: each `Bank` rotates generated visits across its branches, `Branch` asks its `QueuePolicy` how to order waiting visits, transaction subtypes post to the account or loan ledger and record their own accepted bank and branch effects, and a source `Bank` transfers modeled reserves directly to a destination `Bank`. The engine coordinates these interactions when events occur. Transaction execution checks that bank and branch roles match the accounts before posting. `ReserveAccount` is sealed to the concrete `Bank` implementation so accepted settlement cannot call an unknown reserve handler after account balances change.

## Main relationships

```mermaid
classDiagram
    BankTransaction <|-- DepositTransaction
    BankTransaction <|-- WithdrawalTransaction
    BankTransaction <|-- TransferTransaction
    BankTransaction <|-- LoanIssuanceTransaction
    BankTransaction <|-- LoanRepaymentTransaction
    BankTransaction ..> AccountLedger : posts deposits
    BankTransaction ..> LoanLedger : posts loans
    AccountLedger o-- Account : immutable balances
    QueuePolicy <|.. FifoQueuePolicy
    QueuePolicy <|.. PriorityQueuePolicy
    BranchNetwork <|.. Bank
    ReserveAccount <|.. Bank
    Bank *-- Branch : one to four
    Branch *-- QueuePolicy : selects waiting order
    SimulationEngine *-- Bank
    SimulationEngine *-- AccountLedger
    SimulationEngine *-- LoanLedger
    SimulationEngine *-- SimulationEvent : priority calendar
    SimulationView ..> SimulationEngine : commands and snapshots
    SimulationView ..> ScenarioStore
    SimulationView ..> ReportExporter
```

## A customer visit

1. The user selects a transaction, account, branch, amount, service class and arrival delay. Generated customers rotate across their bank's branches.
2. The engine validates the request and places an arrival event on its time-ordered calendar.
3. At arrival, the selected branch registers the customer and applies its queue policy. An idle teller starts the next customer.
4. The engine schedules service completion. When that event is reached, the transaction settles through the appropriate `BankTransaction` subtype.
5. The transaction checks that the branch and reserve accounts belong to the accounts involved. The ledgers then validate and post account and loan changes. The transaction subtype records its accepted effect on banks and branches; a transfer asks its source bank to move reserves to the destination. Rejected operations leave balances unchanged. A loan repayment pays accrued interest before principal.
6. The receipt is added to the audit, service measures are updated, and the next waiting customer may start.

The clock jumps between events. Completion is processed before an arrival at the same time. Playback speed affects only the JavaFX animation, not simulation results.

## Bank and branch financial rules

The default scenario has three banks, two accounts and two branches per bank. Scenario settings allow two to eight banks with editable names, one to fifty accounts per bank, and one to four branches and tellers per branch. Bank summaries roll up deposits, loans, service activity, cash flows and financial results. Branch summaries report local queues, teller capacity, transactions, cash flows and profit/loss.

The default generated mix is 30% deposits, 30% withdrawals, 30% transfers and 10% loan issuance. These percentages are editable and must total 100; realized counts vary by seed. Generated loan principals range from $5,000 to $10,000 in $500 steps. The report shows configured probabilities and the observed loan count. Loan repayments remain manual so they can be matched to an existing loan and checked against the borrower's balance.

Loan interest uses simple annual interest on principal only. The default rate is 5%, and it is editable in scenario settings. Issuing a loan adds principal to the bank's loan asset and credits the same amount to the borrower's deposit. One active facility is tracked per account; additional borrowing must use its originating branch. A borrower can repay at any branch of their bank. Repayments apply accrued interest first, then principal. Interest income remains attributed to the originating branch.

Teller costs default to $25 per staffed teller per simulated hour and accrue whether the teller is busy or idle. They are accrued expenses and payable liabilities. Cash deposits and withdrawals change reserves and customer deposit liabilities together. Inter-bank transfers move reserves between banks. A reserve shortfall is shown as a funding liability so the balance sheet remains balanced.

Bank assets are cash reserves (with negative reserve represented as a shortfall liability), outstanding loan principal and accrued interest receivable. Liabilities include customer deposits, teller costs payable and reserve funding shortfall. Equity is assets minus liabilities. Profit/loss is accrued interest revenue minus teller operating costs. These are teaching assumptions rather than a full banking or regulatory accounting model.

## Extension points

- Change bank, account, branch and teller counts, bank names, and generated operation percentages through `Config` and the scenario form.
- Add a queue discipline by implementing `QueuePolicy` and exposing it through `QueueMode`.
- Add a financial operation by adding it to the `BankTransaction` permits list and operation mapping, then define its account or loan posting and accepted bank and branch effects.
- Change run-time rules and resources through scenario settings: network size and names, teller capacity, queue mode, operation mix, arrival and service means, seed, opening balance, loan rate, and teller cost.
- `ReportExporter` writes the simulation report, including transaction audit entries, as CSV files in a ZIP archive. Keep file handling out of the engine.
- Update JavaFX screens and CSS without moving simulation rules into the presentation layer.

## Existing test coverage

The project tests account conservation and transaction rejection, settlement-role validation, event ordering, queue discipline, reproducible scenarios, multi-seed staffing comparisons, ZIP report contents, loan issuance, interest accrual, repayment order and branch ownership. A separate desktop smoke launcher exercises JavaFX scenario controls and a complete run. These checks establish implementation behavior; empirical validation against observed bank data remains future work.
