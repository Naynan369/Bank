package com.banksim.domain;

import com.banksim.domain.model.*;
import com.banksim.domain.transaction.*;
import com.banksim.domain.strategy.FifoQueuePolicy;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransactionTest {
    private BigDecimal money(String s) { return new BigDecimal(s); }
    private AccountLedger ledger() {
        return new AccountLedger(List.of(new Account("A", "ATL", "Ada", money("100")), new Account("B", "HBR", "Ben", money("200"))));
    }
    private Bank bank(String id) {
        return new Bank(id, id, List.of(new Branch(id + "-B1", id, "Main", 1, new FifoQueuePolicy())));
    }
    private Map<String, Bank> banks() { return Map.of("ATL", bank("ATL"), "HBR", bank("HBR")); }
    private BankTransaction.Receipt execute(BankTransaction transaction, AccountLedger ledger, Map<String, Bank> banks) {
        Bank source = banks.get(ledger.account(transaction.sourceId()).bankId());
        Bank destination = transaction.destinationId() == null ? null
                : banks.get(ledger.account(transaction.destinationId()).bankId());
        return transaction.execute(ledger, null, 0,
                new BankTransaction.BankEffects(source, destination, source.mainBranch()));
    }
    @Test void polymorphicTransactionsCaptureAuditAndPreserveExactBalances() {
        var ledger = ledger(); var banks = banks();
        List<BankTransaction> operations = List.of(new DepositTransaction("A", money("0.01")),
                new WithdrawalTransaction("A", money("10")), new TransferTransaction("A", "B", money("30.01")));
        for (BankTransaction operation : operations) assertTrue(execute(operation, ledger, banks).accepted());
        assertEquals(money("60.00"), ledger.account("A").balance());
        assertEquals(money("230.01"), ledger.account("B").balance());
        var receipt = execute(new TransferTransaction("A", "B", money("10")), ledger, banks);
        assertEquals(money("60.00"), receipt.sourceBefore()); assertEquals(money("50.00"), receipt.sourceAfter());
        assertEquals(money("230.01"), receipt.destinationBefore()); assertEquals(money("240.01"), receipt.destinationAfter());
        assertEquals(money("50.00"), banks.get("ATL").fundingShortfall());
        assertEquals(money("40.01"), banks.get("HBR").cashReserve());
    }
    @Test void rejectedTransferChangesNeitherAccount() {
        var ledger = ledger(); var before = ledger.accounts();
        var receipt = execute(new TransferTransaction("A", "B", money("101")), ledger, banks());
        assertFalse(receipt.accepted()); assertEquals(before, ledger.accounts());
        assertEquals(receipt.sourceBefore(), receipt.sourceAfter()); assertEquals(receipt.destinationBefore(), receipt.destinationAfter());
    }
    @Test void invalidDestinationAndFractionalCentsDoNotPartiallyPost() {
        var ledger = ledger(); var before = ledger.accounts();
        assertThrows(IllegalArgumentException.class, () -> execute(new TransferTransaction("A", "missing", money("5")), ledger, banks()));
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

    @Test void banksExchangeReservesDirectlyWithoutChangingTheirCombinedTotal() {
        Bank atlas = new Bank("ATL", "Atlas", List.of(new Branch("ATL-B1", "ATL", "Main", 1, new FifoQueuePolicy())));
        Bank harbor = new Bank("HBR", "Harbor", List.of(new Branch("HBR-B1", "HBR", "Main", 1, new FifoQueuePolicy())));
        atlas.setOpeningCashReserve(money("1000.00"));
        harbor.setOpeningCashReserve(money("500.00"));
        atlas.transferReservesTo(harbor, money("250.00"));
        assertEquals(money("750.00"), atlas.cashReserve());
        assertEquals(money("750.00"), harbor.cashReserve());
        assertThrows(IllegalArgumentException.class, () -> atlas.transferReservesTo(atlas, money("10.00")));
        assertEquals(money("1500.00"), atlas.cashReserve().add(harbor.cashReserve()));
    }
    @Test void bankRotatesGeneratedVisitsAcrossItsOwnBranches() {
        Branch first = new Branch("ATL-B1", "ATL", "Main", 1, new FifoQueuePolicy());
        Branch second = new Branch("ATL-B2", "ATL", "Second", 1, new FifoQueuePolicy());
        Bank bank = new Bank("ATL", "Atlas", List.of(first, second));
        assertSame(first, bank.nextBranch());
        assertSame(second, bank.nextBranch());
        assertSame(first, bank.nextBranch());
    }
    @Test void invalidSettlementRolesCannotPostAnyAccountOrReserveChange() {
        var ledger = ledger(); var banks = banks();
        Bank source = banks.get("ATL"), destination = banks.get("HBR");
        var accountsBefore = ledger.accounts();
        var transaction = new TransferTransaction("A", "B", money("25"));
        assertThrows(IllegalArgumentException.class, () -> transaction.execute(ledger, null, 0,
                new BankTransaction.BankEffects(source, null, source.mainBranch())));
        assertThrows(IllegalArgumentException.class, () -> transaction.execute(ledger, null, 0,
                new BankTransaction.BankEffects(destination, source, destination.mainBranch())));
        assertThrows(IllegalArgumentException.class, () -> transaction.execute(ledger, null, 0,
                new BankTransaction.BankEffects(source, destination,
                        new Branch("ATL-rogue", "ATL", "Rogue", 1, new FifoQueuePolicy()))));
        assertEquals(accountsBefore, ledger.accounts());
        assertEquals(Money.ZERO, source.cashReserve());
        assertEquals(Money.ZERO, destination.cashReserve());
    }
}
