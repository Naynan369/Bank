package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.LoanLedger;
import java.math.BigDecimal;

public final class TransferTransaction extends BankTransaction {
    public TransferTransaction(String source, String destination, BigDecimal amount) {
        super(source, destination, amount);
        if (destination == null || destination.isBlank()) {
            throw new IllegalArgumentException("Choose a destination account.");
        }
    }

    @Override
    protected Posting post(AccountLedger ledger, LoanLedger loans, String branchId, double time) {
        return Posting.result(ledger.transfer(sourceId(), destinationId(), amount()));
    }
}
