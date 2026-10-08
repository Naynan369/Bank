package com.banksim.domain.model;

import java.math.BigDecimal;

/** Immutable value object. The ledger owns account replacement and monetary invariants. */
public record Account(String id, String bankId, String owner, BigDecimal balance) {
    public Account {
        if (id == null || id.isBlank() || bankId == null || bankId.isBlank() || owner == null || owner.isBlank())
            throw new IllegalArgumentException("An account requires an ID, bank and holder.");
        balance = Money.nonNegative(balance);
    }
    Account withBalance(BigDecimal value) { return new Account(id, bankId, owner, value); }
    @Override public String toString() { return id + " · " + owner; }
}
