package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.LoanLedger;
import java.math.BigDecimal;

public final class WithdrawalTransaction extends BankTransaction {
    public WithdrawalTransaction(String source, BigDecimal amount) {
        super(source, null, amount);
    }

    @Override
    protected Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time) {
        return Posting.result(ledger.withdraw(sourceId(), amount()));
    }
}
