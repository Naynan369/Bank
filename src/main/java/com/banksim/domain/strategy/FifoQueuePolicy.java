package com.banksim.domain.strategy;

import java.util.Comparator;

public final class FifoQueuePolicy implements QueuePolicy {
    @Override public Comparator<Ticket> ordering() { return Comparator.comparingLong(Ticket::sequence); }
}
