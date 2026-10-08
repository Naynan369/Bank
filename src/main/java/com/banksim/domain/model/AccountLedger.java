package com.banksim.domain.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Owns balances; validates an entire posting before publishing any account replacement. */
public final class AccountLedger {
    private final Map<String, Account> accounts = new LinkedHashMap<>();
    public AccountLedger(List<Account> openingAccounts) {
        for (Account account : openingAccounts)
            if (accounts.putIfAbsent(account.id(), account) != null)
                throw new IllegalArgumentException("Duplicate account ID.");
    }
    public Account account(String id) {
        Account value = accounts.get(id);
        if (value == null) throw new IllegalArgumentException("Choose a valid account.");
        return value;
    }
    public List<Account> accounts() { return List.copyOf(accounts.values()); }
    public BigDecimal total() { return accounts.values().stream().map(Account::balance).reduce(Money.ZERO, BigDecimal::add); }
    public void deposit(String id, BigDecimal amount) {
        Account account = account(id);
        accounts.put(id, account.withBalance(account.balance().add(Money.positive(amount))));
    }
    public boolean withdraw(String id, BigDecimal amount) {
        Account account = account(id);
        amount = Money.positive(amount);
        if (account.balance().compareTo(amount) < 0) return false;
        accounts.put(id, account.withBalance(account.balance().subtract(amount)));
        return true;
    }
    public boolean transfer(String sourceId, String destinationId, BigDecimal amount) {
        Account source = account(sourceId), destination = account(destinationId);
        amount = Money.positive(amount);
        if (source.bankId().equals(destination.bankId())) throw new IllegalArgumentException("Choose an account at a different bank.");
        if (source.balance().compareTo(amount) < 0) return false;
        Account debit = source.withBalance(source.balance().subtract(amount));
        Account credit = destination.withBalance(destination.balance().add(amount));
        accounts.put(sourceId, debit);
        accounts.put(destinationId, credit);
        return true;
    }
}
