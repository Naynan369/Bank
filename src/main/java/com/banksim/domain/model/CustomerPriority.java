package com.banksim.domain.model;

/** Priority is a service-class experiment, not a classification of real people. */
public enum CustomerPriority {
    PRIORITY("Priority"), STANDARD("Standard");
    private final String label;
    CustomerPriority(String label) { this.label = label; }
    @Override public String toString() { return label; }
}
