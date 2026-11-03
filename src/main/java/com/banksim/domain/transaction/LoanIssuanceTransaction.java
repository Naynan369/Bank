package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.Branch;
import com.banksim.domain.model.LoanLedger;
import com.banksim.domain.model.ReserveAccount;
import java.math.BigDecimal;

/** Creates a simple-interest loan and credits its principal to the borrower's deposit account. */
public final class LoanIssuanceTransaction extends BankTransaction {
    public LoanIssuanceTransaction(String accountId, BigDecimal amount) { super(accountId, null, amount); }

    @Override
    protected Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time) {
        if (loans == null || branchId == null) return new Posting(false, "Loan service is unavailable", BigDecimal.ZERO, BigDecimal.ZERO);
        String bankId = ledger.account(sourceId()).bankId();
        if (!loans.canIssue(sourceId(), bankId, branchId))
            return new Posting(false, "An existing loan for this account belongs to another branch", BigDecimal.ZERO, BigDecimal.ZERO);
        loans.issue(sourceId(), bankId, branchId, amount());
        ledger.deposit(sourceId(), amount());
        return new Posting(true, "Loan issued", BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Override
    protected void recordAcceptedSettlement(ReserveAccount sourceBank, ReserveAccount destinationBank,
                                            Branch branch, Receipt receipt) {
        branch.recordLoanIssued(amount());
    }
}
