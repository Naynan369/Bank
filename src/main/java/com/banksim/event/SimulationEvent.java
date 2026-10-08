package com.banksim.event;

/** Completion wins ties with arrival; sequence preserves FIFO order for remaining ties. */
public record SimulationEvent(double time, Kind kind, long sequence, long customerId,
                              String branchId, int tellerIndex) implements Comparable<SimulationEvent> {
    public enum Kind { SERVICE_COMPLETE, ARRIVAL }

    @Override public int compareTo(SimulationEvent other) {
        int byTime = Double.compare(time, other.time);
        if (byTime != 0) return byTime;
        int byKind = kind.compareTo(other.kind);
        return byKind != 0 ? byKind : Long.compare(sequence, other.sequence);
    }
}
