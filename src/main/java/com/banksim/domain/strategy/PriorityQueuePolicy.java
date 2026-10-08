package com.banksim.domain.strategy;

import java.util.Comparator;

/** Higher priority first, with stable FIFO ordering inside each class. */
public final class PriorityQueuePolicy implements QueuePolicy {
    @Override public Comparator<Ticket> ordering() {
        return Comparator.comparing(Ticket::priority).thenComparingLong(Ticket::sequence);
    }
}
