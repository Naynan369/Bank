package com.banksim.engine;

import com.banksim.domain.model.CustomerPriority;
import com.banksim.domain.strategy.QueueMode;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.banksim.engine.SimulationEngine.*;

class AdvancedSimulationTest {
    private SimulationEngine run(QueueMode mode) {
        return new SimulationEngine(Config.defaults().toBuilder()
                .meanInterarrival(2).meanService(5).customers(0).queueMode(mode).build());
    }
    private void schedule(SimulationEngine e, double arrival, double service, CustomerPriority priority) {
        e.schedule(Operation.DEPOSIT, "ATL-01", null, BigDecimal.ONE, arrival, service, priority);
    }
    @Test void priorityIsNonPreemptiveAndFifoWithinClass() {
        var e = run(QueueMode.PRIORITY);
        schedule(e, 0, 10, CustomerPriority.STANDARD);
        schedule(e, 1, 1, CustomerPriority.STANDARD);
        schedule(e, 2, 1, CustomerPriority.PRIORITY);
        schedule(e, 3, 1, CustomerPriority.PRIORITY);
        for (int i = 0; i < 4; i++) e.step();
        assertEquals(List.of(3L, 4L, 2L), e.banks().getFirst().waiting());
        e.runToCompletion();
        assertEquals(List.of(0.0, 12.0, 10.0, 11.0), e.customers().stream().map(CustomerView::started).toList());
        assertEquals(List.of(1L, 3L, 4L, 2L), e.audit().stream().map(AuditEntry::customerId).toList());
    }
    @Test void fifoIgnoresPriorityAndAnalyticsMatchHandCalculatedQueue() {
        var e = run(QueueMode.FIFO);
        schedule(e, 0, 10, CustomerPriority.STANDARD);
        schedule(e, 1, 1, CustomerPriority.STANDARD);
        schedule(e, 2, 1, CustomerPriority.PRIORITY);
        e.runToCompletion();
        assertEquals(List.of(0.0, 10.0, 11.0), e.customers().stream().map(CustomerView::started).toList());
        assertEquals(6, e.metrics().averageWait(), 1e-9);
        assertEquals(9, e.metrics().p95Wait(), 1e-9);
        assertEquals(1.0/3, e.metrics().serviceLevel(), 1e-9);
        assertEquals(1.5, e.metrics().averageQueue(), 1e-9);
        assertEquals(10, e.metrics().averageTimeInSystem(), 1e-9);
        assertEquals(15, e.metrics().throughputPerHour(), 1e-9);
        assertEquals(2, e.metrics().peakQueue()); assertEquals(2, e.banks().getFirst().peakQueue());
        assertEquals(0.5, e.banks().getFirst().utilisation(), 1e-9);
        assertEquals(1.5, e.banks().getFirst().averageQueue(), 1e-9);
        assertEquals(7, e.history().size());
    }
    @Test void invalidPriorityDoesNotConsumeSeedOrCreateCustomer() {
        var a = run(QueueMode.FIFO); var b = run(QueueMode.FIFO);
        assertThrows(IllegalArgumentException.class, () -> a.scheduleRandomService(Operation.DEPOSIT, "ATL-01", null, BigDecimal.ONE, 0, null));
        a.scheduleRandomService(Operation.DEPOSIT, "ATL-01", null, BigDecimal.ONE, 0);
        b.scheduleRandomService(Operation.DEPOSIT, "ATL-01", null, BigDecimal.ONE, 0);
        assertEquals(a.customers(), b.customers());
    }
    @Test void invalidBranchDoesNotConsumeSeedOrCustomerId() {
        var a = run(QueueMode.FIFO); var b = run(QueueMode.FIFO);
        assertThrows(IllegalArgumentException.class, () -> a.scheduleRandomService(
                Operation.DEPOSIT, "ATL-01", null, BigDecimal.ONE, 0,
                CustomerPriority.STANDARD, "HBR-B1"));
        assertTrue(a.customers().isEmpty());
        assertTrue(a.events().isEmpty());
        long aId = a.scheduleRandomService(Operation.DEPOSIT, "ATL-01", null, BigDecimal.ONE, 0,
                CustomerPriority.STANDARD, "ATL-B1");
        long bId = b.scheduleRandomService(Operation.DEPOSIT, "ATL-01", null, BigDecimal.ONE, 0,
                CustomerPriority.STANDARD, "ATL-B1");
        assertEquals(bId, aId);
        assertEquals(b.customers(), a.customers());
    }
    @Test void duplicateGenerationIsRejectedAndSnapshotsAreReadOnly() {
        var e = new SimulationEngine(Config.defaults()); e.generateCustomers();
        assertThrows(IllegalStateException.class, e::generateCustomers);
        assertEquals(36, e.customers().size());
        assertThrows(UnsupportedOperationException.class, () -> e.events().clear());
        assertThrows(UnsupportedOperationException.class, () -> e.history().clear());
        e.runToCompletion();
        assertEquals(36, e.audit().size()); assertEquals(73, e.history().size());
        assertThrows(UnsupportedOperationException.class, () -> e.audit().clear());
    }
    @Test void largestAcceptedMeansStillGenerateFiniteRuns() {
        var e = new SimulationEngine(Config.defaults().toBuilder()
                .tellersPerBank(4).meanInterarrival(1_000_000).meanService(1_000_000)
                .customers(500).openingBalance(BigDecimal.ZERO).queueMode(QueueMode.PRIORITY).build());
        e.generateCustomers(); e.runToCompletion();
        assertEquals(500, e.metrics().served());
        assertTrue(Double.isFinite(e.time()));
        assertTrue(Double.isFinite(e.metrics().averageWait()));
        assertTrue(e.metrics().utilisation() >= 0 && e.metrics().utilisation() <= 1);
    }
    @Test void staffingChangesPreserveEveryGeneratedRequestAndServiceDuration() {
        var baseline = Config.defaults().toBuilder().customers(120).openingBalance(BigDecimal.ZERO).build();
        var a = new SimulationEngine(baseline);
        var b = new SimulationEngine(baseline.toBuilder()
                .tellersPerBank(4).queueMode(QueueMode.PRIORITY).build());
        a.generateCustomers(); b.generateCustomers();
        assertEquals(a.customers(), b.customers());
        assertEquals(24, a.customers().stream().filter(c -> c.priority() == CustomerPriority.PRIORITY).count());
        assertTrue(a.customers().stream().filter(c -> c.priority() == CustomerPriority.PRIORITY).allMatch(c -> c.id() % 5 == 0));
    }
}
