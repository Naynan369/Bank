package com.banksim.domain;

import com.banksim.domain.model.*;
import com.banksim.domain.transaction.*;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransactionTest {
    private BigDecimal money(String s) { return new BigDecimal(s); }
    private AccountLedger ledger() {
        return new AccountLedger(List.of(new Account("A", "ATL", "Ada", money("100")), new Account("B", "HBR", "Ben", money("200"))));
    }
    @Test void polymorphicTransactionsCaptureAuditAndPreserveExactBalances() {
        var ledger = ledger();
        List<BankTransaction> operations = List.of(new DepositTransaction("A", money("0.01")),
                new WithdrawalTransaction("A", money("10")), new TransferTransaction("A", "B", money("30.01")));
        for (BankTransaction operation : operations) assertTrue(operation.execute(ledger).accepted());
        assertEquals(money("60.00"), ledger.account("A").balance());
        assertEquals(money("230.01"), ledger.account("B").balance());
        var receipt = new TransferTransaction("A", "B", money("10")).execute(ledger);
        assertEquals(money("60.00"), receipt.sourceBefore()); assertEquals(money("50.00"), receipt.sourceAfter());
        assertEquals(money("230.01"), receipt.destinationBefore()); assertEquals(money("240.01"), receipt.destinationAfter());
    }
    @Test void rejectedTransferChangesNeitherAccount() {
        var ledger = ledger(); var before = ledger.accounts();
        var receipt = new TransferTransaction("A", "B", money("101")).execute(ledger);
        assertFalse(receipt.accepted()); assertEquals(before, ledger.accounts());
        assertEquals(receipt.sourceBefore(), receipt.sourceAfter()); assertEquals(receipt.destinationBefore(), receipt.destinationAfter());
    }
    @Test void invalidDestinationAndFractionalCentsDoNotPartiallyPost() {
        var ledger = ledger(); var before = ledger.accounts();
        assertThrows(IllegalArgumentException.class, () -> new TransferTransaction("A", "missing", money("5")).execute(ledger));
        assertThrows(IllegalArgumentException.class, () -> new DepositTransaction("A", money("0.001")));
        assertThrows(IllegalArgumentException.class, () -> new WithdrawalTransaction("A", BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new Account("A", "ATL", "Ada", money("-1")));
        assertEquals(before, ledger.accounts());
    }
    @Test void publishedAccountSnapshotsCannotBeMutatedAndRemainStable() {
        var ledger = ledger(); var snapshot = ledger.accounts();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.clear());
        ledger.deposit("A", money("10"));
        assertEquals(money("100.00"), snapshot.getFirst().balance());
        assertEquals(money("110.00"), ledger.account("A").balance());
    }
}
