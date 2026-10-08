package com.banksim.domain.strategy;

import com.banksim.domain.model.CustomerPriority;
import java.util.Comparator;

/** Strategy contract. Selection changes only waiting order; service is never preempted. */
public interface QueuePolicy {
    record Ticket(long customerId, CustomerPriority priority, long sequence) {}
    Comparator<Ticket> ordering();
}
