package com.banksim.domain.model;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** A bank owns branches and aggregates their operational and cash-flow measures. */
public final class Bank implements BranchNetwork, ReserveAccount {
    private final String id;
    private final String name;
    private final List<Branch> branches;
    private int peakQueue;
    private int nextBranchIndex;
    private BigDecimal cashReserve = Money.ZERO;
    private boolean openingReservesSet;

    public Bank(String id, String name, List<Branch> branches) {
        if (id == null || id.isBlank() || name == null || name.isBlank())
            throw new IllegalArgumentException("A bank requires an ID and name.");
        if (branches == null || branches.isEmpty())
            throw new IllegalArgumentException("A bank must have at least one branch.");
        this.id = id;
        this.name = name;
        this.branches = List.copyOf(branches);
        Set<String> branchIds = new HashSet<>();
        for (Branch branch : this.branches) {
            Objects.requireNonNull(branch);
            if (!id.equals(branch.bankId()))
                throw new IllegalArgumentException("Every branch must belong to this bank.");
            if (!branchIds.add(branch.id()))
                throw new IllegalArgumentException("Branch IDs must be unique within a bank.");
        }
    }

    public String id() { return id; }
    public String name() { return name; }
    public List<Branch> branches() { return branches; }
    public Branch mainBranch() { return branches.getFirst(); }
    /** Rotate generated visits across this bank's branches. */
    public Branch nextBranch() {
        Branch branch = branches.get(nextBranchIndex);
        nextBranchIndex = (nextBranchIndex + 1) % branches.size();
        return branch;
    }

    /** Opening reserves back opening customer deposits. A negative balance represents short-term funding. */
    public void setOpeningCashReserve(BigDecimal amount) {
        if (openingReservesSet) throw new IllegalStateException("Opening reserves are already set.");
        cashReserve = Money.nonNegative(amount);
        openingReservesSet = true;
    }

    public void recordCashDeposit(BigDecimal amount) { cashReserve = cashReserve.add(Money.nonNegative(amount)); }
    public void recordCashWithdrawal(BigDecimal amount) { cashReserve = cashReserve.subtract(Money.nonNegative(amount)); }
    /** A settled inter-bank transfer moves reserves directly between the two banks. */
    public void transferReservesTo(ReserveAccount destination, BigDecimal amount) {
        if (destination == null || destination == this || id.equals(destination.id()))
            throw new IllegalArgumentException("Choose a different destination bank.");
        amount = Money.positive(amount);
        recordCashWithdrawal(amount);
        destination.recordCashDeposit(amount);
    }
    public BigDecimal cashReserve() { return cashReserve.max(Money.ZERO); }
    public BigDecimal fundingShortfall() { return cashReserve.negate().max(Money.ZERO); }

    public int activeCustomerCount() {
        Set<Long> customers = new HashSet<>();
        branches.forEach(branch -> customers.addAll(branch.activeCustomers()));
        return customers.size();
    }

    public int transactionsProcessed() {
        return branches.stream().mapToInt(Branch::transactionsProcessed).sum();
    }

    public int startedServices() {
        return branches.stream().mapToInt(Branch::startedServices).sum();
    }

    public double averageWait() {
        int count = startedServices();
        return count == 0 ? 0 : branches.stream().mapToDouble(Branch::totalWait).sum() / count;
    }

    public double averageServiceTime() {
        int count = transactionsProcessed();
        return count == 0 ? 0 : branches.stream()
                .mapToDouble(branch -> branch.averageServiceTime() * branch.transactionsProcessed()).sum() / count;
    }

    public BigDecimal cashInflows() {
        return branches.stream().map(Branch::cashInflows).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal cashOutflows() {
        return branches.stream().map(Branch::cashOutflows).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal interestRevenue() {
        return branches.stream().map(Branch::interestRevenue).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal tellerCosts() {
        return branches.stream().map(Branch::tellerCosts).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal profitLoss() { return interestRevenue().subtract(tellerCosts()); }

    public int waitingCount() { return branches.stream().mapToInt(Branch::waitingCount).sum(); }
    public int busyCount() { return branches.stream().mapToInt(Branch::busyCount).sum(); }
    public int tellerCount() { return branches.stream().mapToInt(Branch::tellerCount).sum(); }
    public int peakQueue() { return peakQueue; }
    public void observeQueue() { peakQueue = Math.max(peakQueue, waitingCount()); }

    public double averageQueue(double time) {
        if (time == 0) return 0;
        return branches.stream().mapToDouble(Branch::queueArea).sum() / time;
    }

    public double utilisation(double time) {
        if (time == 0 || tellerCount() == 0) return 0;
        return branches.stream().mapToDouble(Branch::busyArea).sum() / (time * tellerCount());
    }
}
