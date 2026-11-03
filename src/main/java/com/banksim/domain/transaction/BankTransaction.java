package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.Bank;
import com.banksim.domain.model.Branch;
import com.banksim.domain.model.LoanLedger;
import com.banksim.domain.model.Money;
import com.banksim.domain.model.ReserveAccount;
import java.math.BigDecimal;
import java.util.Objects;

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
    public record BankEffects(ReserveAccount sourceBank, ReserveAccount destinationBank, Branch branch) {
        public BankEffects {
            Objects.requireNonNull(sourceBank);
            Objects.requireNonNull(branch);
        }
    }

    public final Receipt execute(AccountLedger ledger, LoanLedger loans, double time, BankEffects effects) {
        Objects.requireNonNull(ledger);
        Objects.requireNonNull(effects);
        if (!Double.isFinite(time) || time < 0)
            throw new IllegalArgumentException("Settlement time must be finite and nonnegative.");
        String sourceBankId = ledger.account(sourceId).bankId();
        if (!sourceBankId.equals(effects.sourceBank().id())
                || !sourceBankId.equals(effects.branch().bankId())
                || !((Bank) effects.sourceBank()).branches().contains(effects.branch()))
            throw new IllegalArgumentException("The branch and reserve account must belong to the source bank.");
        if (destinationId == null) {
            if (effects.destinationBank() != null)
                throw new IllegalArgumentException("This transaction has no destination bank.");
        } else {
            String destinationBankId = ledger.account(destinationId).bankId();
            if (sourceBankId.equals(destinationBankId) || effects.destinationBank() == null
                    || !destinationBankId.equals(effects.destinationBank().id()))
                throw new IllegalArgumentException("The destination reserve account must belong to another bank.");
        }
        BigDecimal before = ledger.account(sourceId).balance();
        BigDecimal destinationBefore = destinationId == null ? null : ledger.account(destinationId).balance();
        Posting posting = post(ledger, loans, effects.branch().id(), time);
        Receipt receipt = new Receipt(posting.accepted(), posting.message(), before, ledger.account(sourceId).balance(),
                destinationBefore, destinationId == null ? null : ledger.account(destinationId).balance(),
                posting.principal(), posting.interest());
        if (receipt.accepted())
            recordAcceptedSettlement(effects.sourceBank(), effects.destinationBank(), effects.branch(), receipt);
        return receipt;
    }
    protected abstract Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time);
    protected abstract void recordAcceptedSettlement(ReserveAccount sourceBank, ReserveAccount destinationBank,
                                                     Branch branch, Receipt receipt);
}
