package com.banksim.domain.transaction;

import com.banksim.domain.model.AccountLedger;
import com.banksim.domain.model.Branch;
import com.banksim.domain.model.LoanLedger;
import com.banksim.domain.model.ReserveAccount;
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

    @Override
    protected void recordAcceptedSettlement(ReserveAccount sourceBank, ReserveAccount destinationBank,
                                            Branch branch, Receipt receipt) {
        sourceBank.transferReservesTo(destinationBank, amount());
    }
}
