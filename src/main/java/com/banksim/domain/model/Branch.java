package com.banksim.domain.model;

import com.banksim.domain.strategy.QueuePolicy;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;

/** A bank location that owns its tellers, waiting line, and service statistics. */
public final class Branch {
    private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);
    private static final MathContext COST_CONTEXT = new MathContext(24, RoundingMode.HALF_EVEN);
    private final String id;
    private final String bankId;
    private final String name;
    private final QueuePolicy policy;
    private final PriorityQueue<QueuePolicy.Ticket> waiting;
    private final long[] tellers;
    private final Set<Long> activeCustomers = new HashSet<>();
    private long sequence;
    private double busyArea, queueArea, totalWait, totalServiceTime;
    private int peakQueue;
    private int startedServices, transactionsProcessed;
    private BigDecimal cashInflows = Money.ZERO, cashOutflows = Money.ZERO;
    private BigDecimal loansIssued = Money.ZERO, principalRepaid = Money.ZERO;
    private BigDecimal interestRevenue = Money.ZERO, tellerCosts = Money.ZERO;
    private BigDecimal preciseTellerCosts = BigDecimal.ZERO;

    public Branch(String id, String bankId, String name, int tellerCount, QueuePolicy policy) {
        if (id == null || id.isBlank() || bankId == null || bankId.isBlank()
                || name == null || name.isBlank())
            throw new IllegalArgumentException("A branch requires an ID, bank and name.");
        if (tellerCount < 1 || tellerCount > 4)
            throw new IllegalArgumentException("Choose 1–4 tellers.");
        this.id = id;
        this.bankId = bankId;
        this.name = name;
        this.policy = Objects.requireNonNull(policy);
        waiting = new PriorityQueue<>(policy.ordering());
        tellers = new long[tellerCount];
        Arrays.fill(tellers, -1);
    }

    public String id() { return id; }
    public String bankId() { return bankId; }
    public String name() { return name; }

    public void registerCustomer(long customerId) {
        if (customerId <= 0 || !activeCustomers.add(customerId))
            throw new IllegalArgumentException("Customer must be registered once with a positive ID.");
    }

    public void recordStartedService(double waitMinutes) {
        totalWait += waitMinutes;
        startedServices++;
    }

    public void recordCompletedService(double serviceMinutes) {
        totalServiceTime += serviceMinutes;
        transactionsProcessed++;
    }

    public void recordCashInflow(BigDecimal amount) {
        cashInflows = cashInflows.add(Money.nonNegative(amount));
    }

    public void recordCashOutflow(BigDecimal amount) {
        cashOutflows = cashOutflows.add(Money.nonNegative(amount));
    }

    public void recordLoanIssued(BigDecimal amount) {
        loansIssued = loansIssued.add(Money.nonNegative(amount));
    }

    public void recordPrincipalRepaid(BigDecimal amount) {
        principalRepaid = principalRepaid.add(Money.nonNegative(amount));
    }

    public void recordInterestRevenue(BigDecimal amount) {
        interestRevenue = interestRevenue.add(Money.nonNegative(amount));
    }

    public void recordTellerCost(BigDecimal amount) {
        tellerCosts = tellerCosts.add(Money.nonNegative(amount));
    }

    /** Carries sub-cent accrual forward and recognizes cents only when the accumulated total reaches them. */
    public BigDecimal accrueTellerCost(BigDecimal hourlyRate, double elapsedMinutes) {
        if (elapsedMinutes <= 0 || tellerCount() == 0 || hourlyRate.signum() == 0) return Money.ZERO;
        BigDecimal before = preciseTellerCosts.setScale(2, RoundingMode.HALF_UP);
        BigDecimal increment = hourlyRate.multiply(BigDecimal.valueOf(tellerCount()), COST_CONTEXT)
                .multiply(BigDecimal.valueOf(elapsedMinutes), COST_CONTEXT)
                .divide(MINUTES_PER_HOUR, COST_CONTEXT);
        preciseTellerCosts = preciseTellerCosts.add(increment, COST_CONTEXT);
        tellerCosts = preciseTellerCosts.setScale(2, RoundingMode.HALF_UP);
        return tellerCosts.subtract(before);
    }

    public void enqueue(long customer, CustomerPriority priority) {
        waiting.add(new QueuePolicy.Ticket(customer, Objects.requireNonNull(priority), sequence++));
    }

    public long beginService(int teller) {
        if (tellers[teller] != -1 || waiting.isEmpty())
            throw new IllegalStateException("Teller or queue is unavailable.");
        return tellers[teller] = waiting.remove().customerId();
    }

    public void completeService(int teller, long customer) {
        if (tellers[teller] != customer)
            throw new IllegalStateException("Service completion does not match its teller.");
        if (!activeCustomers.remove(customer))
            throw new IllegalStateException("Completed customer is not active at this branch.");
        tellers[teller] = -1;
    }

    public int idleTeller() {
        for (int i = 0; i < tellers.length; i++) if (tellers[i] == -1) return i;
        return -1;
    }

    public int busyCount() { return (int) Arrays.stream(tellers).filter(id -> id != -1).count(); }
    public int waitingCount() { return waiting.size(); }
    public int tellerCount() { return tellers.length; }
    public int activeCustomerCount() { return activeCustomers.size(); }
    public Set<Long> activeCustomers() { return Set.copyOf(activeCustomers); }
    public int startedServices() { return startedServices; }
    public int transactionsProcessed() { return transactionsProcessed; }
    public double totalWait() { return totalWait; }
    public double averageWait() { return startedServices == 0 ? 0 : totalWait / startedServices; }
    public double averageServiceTime() { return transactionsProcessed == 0 ? 0 : totalServiceTime / transactionsProcessed; }
    public BigDecimal cashInflows() { return cashInflows; }
    public BigDecimal cashOutflows() { return cashOutflows; }
    public BigDecimal loansIssued() { return loansIssued; }
    public BigDecimal principalRepaid() { return principalRepaid; }
    public BigDecimal interestRevenue() { return interestRevenue; }
    public BigDecimal tellerCosts() { return tellerCosts; }
    public BigDecimal profitLoss() { return interestRevenue.subtract(tellerCosts); }
    public List<Long> tellers() { return Arrays.stream(tellers).boxed().toList(); }
    public List<Long> waiting() {
        return waiting.stream().sorted(policy.ordering()).map(QueuePolicy.Ticket::customerId).toList();
    }
    public void accumulate(double elapsed) {
        busyArea += busyCount() * elapsed;
        queueArea += waitingCount() * elapsed;
    }
    public double busyArea() { return busyArea; }
    public double queueArea() { return queueArea; }
    public void observeQueue() { peakQueue = Math.max(peakQueue, waiting.size()); }
    public int peakQueue() { return peakQueue; }
    public double utilisation(double time) { return time == 0 ? 0 : busyArea / (time * tellers.length); }
    public double averageQueue(double time) { return time == 0 ? 0 : queueArea / time; }
}
