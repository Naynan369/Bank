package com.banksim.domain.strategy;

public enum QueueMode {
    FIFO("First come, first served"), PRIORITY("Priority, then arrival order");
    private final String label;
    QueueMode(String label) { this.label = label; }
    public QueuePolicy createPolicy() {
        return this == FIFO ? new FifoQueuePolicy() : new PriorityQueuePolicy();
    }
    @Override public String toString() { return label; }
}
