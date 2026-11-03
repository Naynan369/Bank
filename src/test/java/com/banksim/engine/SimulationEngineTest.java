package com.banksim.engine;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static com.banksim.engine.SimulationEngine.*;
import static org.junit.jupiter.api.Assertions.*;

class SimulationEngineTest {
    private SimulationEngine engine(int tellers) {
        return new SimulationEngine(Config.defaults().toBuilder()
                .tellersPerBank(tellers).meanInterarrival(2).meanService(5).customers(0).build());
    }
    private BigDecimal amount(String value) { return new BigDecimal(value); }
    private BigDecimal balance(SimulationEngine e, String id) {
        return e.accounts().stream().filter(a -> a.id().equals(id)).findFirst().orElseThrow().balance();
    }
    private void drain(SimulationEngine e) {
        int steps = 0;
        while (e.step()) assertTrue(++steps < 2000, "Calendar should drain");
    }

    @Test void fifoQueueAndTimeWeightedMetrics() {
        SimulationEngine e = engine(1);
        e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 2, 5);
        e.schedule(Operation.DEPOSIT, "ATL-02", null, amount("10"), 3, 2);
        e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 3, 1);
        e.step();
        assertEquals(2, e.time());
        assertEquals(amount("1000.00"), balance(e, "ATL-01"), "Money changes at completion, not arrival");
        e.step(); e.step();
        assertEquals(List.of(2L, 3L), e.banks().getFirst().waiting());
        drain(e);
        assertEquals(List.of(2.0, 7.0, 9.0), e.customers().stream().map(CustomerView::started).toList());
        assertEquals(List.of(7.0, 9.0, 10.0), e.customers().stream().map(CustomerView::finished).toList());
        assertEquals(10.0 / 3, e.metrics().averageWait(), 1e-9);
        assertEquals(1.0, e.metrics().averageQueue(), 1e-9);
        assertEquals(8.0 / 60, e.metrics().utilisation(), 1e-9);
        assertEquals(0, e.metrics().waiting());
    }

    @Test void multipleTellersServeInParallel() {
        SimulationEngine e = engine(2);
        for (int i = 0; i < 3; i++) e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 0, 5);
        e.step(); e.step(); e.step();
        assertEquals(2, e.metrics().busyTellers());
        assertEquals(1, e.metrics().waiting());
        drain(e);
        assertEquals(List.of(0.0, 0.0, 5.0), e.customers().stream().map(CustomerView::started).toList());
        assertEquals(10, e.time());
    }

    @Test void differentBanksHaveIndependentQueues() {
        SimulationEngine e = engine(1);
        e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 0, 5);
        e.schedule(Operation.DEPOSIT, "HBR-01", null, amount("10"), 0, 7);
        drain(e);
        assertEquals(List.of(0.0, 0.0), e.customers().stream().map(CustomerView::started).toList());
        assertEquals(7, e.time());
    }

    @Test void completionPrecedesArrivalAtSameTimestamp() {
        SimulationEngine e = engine(1);
        e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 0, 5);
        e.schedule(Operation.DEPOSIT, "ATL-02", null, amount("10"), 5, 2);
        e.step(); e.step();
        assertEquals(Status.COMPLETED, e.customers().get(0).status());
        assertEquals(Status.SCHEDULED, e.customers().get(1).status());
        e.step();
        assertEquals(0, e.customers().get(1).waitTime());
    }

    @Test void depositsWithdrawalsAndTransfersPreserveExactMoney() {
        SimulationEngine e = engine(1);
        e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("125.50"), 0, 1);
        e.schedule(Operation.WITHDRAWAL, "ATL-01", null, amount("25.25"), 0, 1);
        e.schedule(Operation.TRANSFER, "ATL-01", "HBR-01", amount("100.25"), 0, 1);
        drain(e);
        assertEquals(amount("1000.00"), balance(e, "ATL-01"));
        assertEquals(amount("1100.25"), balance(e, "HBR-01"));
        assertEquals(amount("6100.25"), e.metrics().totalBalance());
        assertEquals(amount("2000.00"), e.banks().get(0).cashReserves());
        assertEquals(amount("2100.25"), e.banks().get(1).cashReserves());
    }

    @Test void parallelWithdrawalsCannotOverdrawAnAccount() {
        SimulationEngine e = engine(2);
        e.schedule(Operation.WITHDRAWAL, "ATL-01", null, amount("800"), 0, 1);
        e.schedule(Operation.TRANSFER, "ATL-01", "HBR-01", amount("800"), 0, 2);
        drain(e);
        assertEquals(1, e.metrics().rejected());
        assertEquals(amount("200.00"), balance(e, "ATL-01"));
        assertEquals(amount("1000.00"), balance(e, "HBR-01"));
        assertEquals("Insufficient funds", e.customers().get(1).result());
    }

    @Test void seededRunsAreReproducibleAndConserveMoneyAfterEveryEvent() {
        SimulationEngine a = new SimulationEngine(Config.defaults());
        SimulationEngine b = new SimulationEngine(Config.defaults());
        a.generateCustomers(); b.generateCustomers();
        assertEquals(a.customers(), b.customers());
        int events = 0;
        double previous = 0;
        while (a.step()) {
            assertTrue(b.step());
            assertTrue(a.time() >= previous);
            previous = a.time();
            assertEquals(a.customers(), b.customers());
            assertEquals(a.accounts(), b.accounts());
            BigDecimal issued = a.audit().stream()
                    .filter(entry -> entry.receipt().accepted() && entry.operation() == Operation.LOAN_ISSUANCE)
                    .map(AuditEntry::amount).reduce(amount("0.00"), BigDecimal::add);
            BigDecimal repaid = a.audit().stream()
                    .filter(entry -> entry.receipt().accepted() && entry.operation() == Operation.LOAN_REPAYMENT)
                    .map(AuditEntry::amount).reduce(amount("0.00"), BigDecimal::add);
            assertEquals(amount("6000.00").add(a.metrics().deposited()).subtract(a.metrics().withdrawn())
                    .add(issued).subtract(repaid), a.metrics().totalBalance());
            assertTrue(a.accounts().stream().allMatch(account -> account.balance().signum() >= 0));
            events++;
        }
        assertEquals(72, events);
        assertFalse(b.hasEvents());
        assertEquals(36, a.metrics().served());
        assertEquals(0, a.metrics().busyTellers());
        assertEquals(0, a.metrics().waiting());
    }

    @Test void invalidRequestsDoNotChangeState() {
        SimulationEngine e = engine(1);
        assertThrows(IllegalArgumentException.class, () -> e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("0"), 0, 1));
        assertThrows(IllegalArgumentException.class, () -> e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("0.001"), 0, 1));
        assertThrows(IllegalArgumentException.class, () -> e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), Double.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> e.schedule(Operation.TRANSFER, "ATL-01", "ATL-02", amount("10"), 0, 1));
        assertThrows(IllegalArgumentException.class, () -> e.schedule(Operation.DEPOSIT, "missing", null, amount("10"), 0, 1));
        assertThrows(IllegalArgumentException.class, () -> e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 0, 0));
        assertTrue(e.customers().isEmpty());
        assertFalse(e.step());
        e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 3, 1);
        e.step();
        assertThrows(IllegalArgumentException.class, () -> e.schedule(Operation.DEPOSIT, "ATL-01", null, amount("10"), 2, 1));
        assertEquals(1, e.customers().size());
    }

    @Test void emptyRunAndZeroOpeningBalancesAreSupported() {
        SimulationEngine e = new SimulationEngine(Config.defaults().toBuilder()
                .meanInterarrival(2).meanService(3).customers(0).seed(4)
                .openingBalance(BigDecimal.ZERO).build());
        e.generateCustomers();
        assertFalse(e.hasEvents());
        assertEquals(0, e.metrics().averageWait());
        assertEquals(0, e.metrics().utilisation());
        e.schedule(Operation.WITHDRAWAL, "ATL-01", null, amount("1"), 0, 1);
        drain(e);
        assertEquals(1, e.metrics().rejected());
    }

    @Test void bankAndAccountCountsCanBeConfigured() {
        var config = new Config(1, 2, 5, 18, 42, amount("1000.00"),
                com.banksim.domain.strategy.QueueMode.FIFO, 2, amount("0.05"), amount("25.00"), 4, 3);
        var e = new SimulationEngine(config);
        assertEquals(4, e.banks().size());
        assertEquals(12, e.accounts().size());
        assertTrue(e.banks().stream().allMatch(bank -> bank.cashReserves().compareTo(amount("3000.00")) == 0));
        e.generateCustomers();
        e.runToCompletion();
        assertEquals(18, e.metrics().served());
    }

    @Test void configCopyChangesOnlySelectedSettingsAndStillValidates() {
        Config base = Config.defaults();
        Config changed = base.toBuilder().tellersPerBank(3).seed(99).build();
        assertEquals(1, base.tellersPerBank());
        assertEquals(42, base.seed());
        assertEquals(3, changed.tellersPerBank());
        assertEquals(99, changed.seed());
        assertEquals(base.openingBalance(), changed.openingBalance());
        assertThrows(IllegalArgumentException.class, () -> base.toBuilder().bankCount(9).build());
    }

    @Test void namedBanksAndCustomWorkloadMixDriveTheGeneratedRun() {
        var names = List.of("North", "South", "East", "West", "River", "Hill");
        var config = Config.defaults().toBuilder().bankCount(6).bankNames(names)
                .operationMix(new OperationMix(100, 0, 0, 0)).customers(24).build();
        var engine = new SimulationEngine(config);
        assertEquals(names, engine.banks().stream().map(BankView::name).toList());
        assertEquals("B05-01", engine.accounts().get(8).id());
        engine.generateCustomers();
        assertTrue(engine.customers().stream().allMatch(visit -> visit.operation() == Operation.DEPOSIT));
        engine.runToCompletion();
        assertEquals(0, engine.metrics().rejected());
        assertEquals(24, engine.metrics().completed());
        assertThrows(IllegalArgumentException.class, () -> config.toBuilder()
                .operationMix(new OperationMix(10, 10, 10, 10)).build());
        assertThrows(IllegalArgumentException.class, () -> config.toBuilder()
                .bankNames(List.of("North", "north")).build());
    }
}
