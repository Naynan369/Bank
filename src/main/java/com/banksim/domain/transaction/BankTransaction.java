package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.LoanLedger;
import com.banksim.domain.model.Money;
import java.math.BigDecimal;

/** Template method: shared audit capture surrounds a polymorphic monetary operation. */
public abstract sealed class BankTransaction permits DepositTransaction, WithdrawalTransaction, TransferTransaction,
        LoanIssuanceTransaction, LoanRepaymentTransaction {
    private final String sourceId, destinationId;
    private final BigDecimal amount;
    protected BankTransaction(String sourceId, String destinationId, BigDecimal amount) {
        if (sourceId == null || sourceId.isBlank()) throw new IllegalArgumentException("Choose an account.");
        this.sourceId = sourceId; this.destinationId = destinationId; this.amount = Money.positive(amount);
    }
    public final String sourceId() { return sourceId; }
    public final String destinationId() { return destinationId; }
    public final BigDecimal amount() { return amount; }
    public record Receipt(boolean accepted, String message, BigDecimal sourceBefore, BigDecimal sourceAfter,
                          BigDecimal destinationBefore, BigDecimal destinationAfter,
                          BigDecimal principalSettled, BigDecimal interestSettled) {
        public Receipt(boolean accepted, String message, BigDecimal sourceBefore, BigDecimal sourceAfter,
                       BigDecimal destinationBefore, BigDecimal destinationAfter) {
            this(accepted, message, sourceBefore, sourceAfter, destinationBefore, destinationAfter,
                    Money.ZERO, Money.ZERO);
        }
    }

    protected record Posting(boolean accepted, String message, BigDecimal principal, BigDecimal interest) {
        public static Posting result(boolean accepted) {
            return new Posting(accepted, accepted ? "Settled successfully" : "Insufficient funds", Money.ZERO, Money.ZERO);
        }
    }

    public final Receipt execute(AccountLedger ledger) {
        return execute(ledger, null, null, 0);
    }

    public final Receipt execute(AccountLedger ledger, LoanLedger loans, String branchId, double time) {
        BigDecimal before = ledger.account(sourceId).balance();
        BigDecimal destinationBefore = destinationId == null ? null : ledger.account(destinationId).balance();
        Posting posting = post(ledger, loans, branchId, time);
        return new Receipt(posting.accepted(), posting.message(), before, ledger.account(sourceId).balance(),
                destinationBefore, destinationId == null ? null : ledger.account(destinationId).balance(),
                posting.principal(), posting.interest());
    }
    protected abstract Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time);
}
