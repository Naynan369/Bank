package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.Branch;
import com.banksim.domain.model.LoanLedger;
import com.banksim.domain.model.ReserveAccount;
import java.math.BigDecimal;

public final class DepositTransaction extends BankTransaction {
    public DepositTransaction(String source, BigDecimal amount) {
        super(source, null, amount);
    }

    @Override
    protected Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time) {
        ledger.deposit(sourceId(), amount());
        return Posting.result(true);
    }

    @Override
    protected void recordAcceptedSettlement(ReserveAccount sourceBank, ReserveAccount destinationBank,
                                            Branch branch, Receipt receipt) {
        sourceBank.recordCashDeposit(amount());
        branch.recordCashInflow(amount());
    }
}
