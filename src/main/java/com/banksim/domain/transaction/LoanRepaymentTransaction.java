package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.Branch;
import com.banksim.domain.model.LoanLedger;
import com.banksim.domain.model.ReserveAccount;
import java.math.BigDecimal;

/** Repays interest first, then principal, from the borrower's deposit account. */
public final class LoanRepaymentTransaction extends BankTransaction {
    public LoanRepaymentTransaction(String accountId, BigDecimal amount) { super(accountId, null, amount); }

    @Override
    protected Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time) {
        if (loans == null) return new Posting(false, "Loan service is unavailable", BigDecimal.ZERO, BigDecimal.ZERO);
        if (ledger.account(sourceId()).balance().compareTo(amount()) < 0)
            return new Posting(false, "Insufficient funds", BigDecimal.ZERO, BigDecimal.ZERO);
        LoanLedger.Repayment repayment = loans.repay(sourceId(), amount());
        if (!repayment.accepted()) return new Posting(false, repayment.message(), BigDecimal.ZERO, BigDecimal.ZERO);
        if (!ledger.withdraw(sourceId(), amount()))
            throw new IllegalStateException("Account balance changed during loan settlement.");
        return new Posting(true, repayment.message(), repayment.principal(), repayment.interest());
    }

    @Override
    protected void recordAcceptedSettlement(ReserveAccount sourceBank, ReserveAccount destinationBank,
                                            Branch branch, Receipt receipt) {
        branch.recordPrincipalRepaid(receipt.principalSettled());
    }
}
