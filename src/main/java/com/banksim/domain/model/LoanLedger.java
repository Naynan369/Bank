package com.banksim.domain.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tracks one simple-interest loan facility per customer account. */
public final class LoanLedger {
    private static final BigDecimal MINUTES_PER_YEAR = new BigDecimal("525600");
    private static final MathContext ACCRUAL_CONTEXT = new MathContext(24, RoundingMode.HALF_EVEN);

    private static final class Loan {
        final String accountId, bankId, branchId;
        BigDecimal principal;
        BigDecimal interestDue = BigDecimal.ZERO;
        Loan(String accountId, String bankId, String branchId, BigDecimal principal) {
            this.accountId = accountId; this.bankId = bankId; this.branchId = branchId; this.principal = principal;
        }
    }

    public record Repayment(boolean accepted, BigDecimal principal, BigDecimal interest, String message) {}
    public record Accrual(String bankId, String branchId, BigDecimal interest) {}
    public record LoanView(String accountId, String bankId, String branchId,
                           BigDecimal principal, BigDecimal interestDue, BigDecimal totalDue) {}

    private final Map<String, Loan> loans = new LinkedHashMap<>();

    public boolean canIssue(String accountId, String bankId, String branchId) {
        Loan loan = loans.get(accountId);
        return loan == null || (loan.bankId.equals(bankId) && loan.branchId.equals(branchId));
    }

    public void issue(String accountId, String bankId, String branchId, BigDecimal amount) {
        amount = Money.positive(amount);
        if (!canIssue(accountId, bankId, branchId))
            throw new IllegalArgumentException("An existing loan for this account belongs to another branch.");
        Loan loan = loans.get(accountId);
        if (loan == null) loans.put(accountId, new Loan(accountId, bankId, branchId, amount));
        else loan.principal = loan.principal.add(amount);
    }

    /** Accrues simple interest by simulated elapsed time; interest is credited to its originating branch. */
    public List<Accrual> accrue(double elapsedMinutes, BigDecimal annualRate) {
        if (elapsedMinutes <= 0 || loans.isEmpty() || annualRate.signum() == 0) return List.of();
        BigDecimal elapsed = BigDecimal.valueOf(elapsedMinutes);
        List<Accrual> changes = new ArrayList<>();
        for (Loan loan : loans.values()) {
            BigDecimal before = cents(loan.interestDue);
            BigDecimal earned = loan.principal.multiply(annualRate, ACCRUAL_CONTEXT)
                    .multiply(elapsed, ACCRUAL_CONTEXT).divide(MINUTES_PER_YEAR, ACCRUAL_CONTEXT);
            loan.interestDue = loan.interestDue.add(earned, ACCRUAL_CONTEXT);
            BigDecimal recognized = cents(loan.interestDue).subtract(before);
            if (recognized.signum() > 0) changes.add(new Accrual(loan.bankId, loan.branchId, recognized));
        }
        return List.copyOf(changes);
    }

    public Repayment repay(String accountId, BigDecimal amount) {
        amount = Money.positive(amount);
        Loan loan = loans.get(accountId);
        if (loan == null) return new Repayment(false, Money.ZERO, Money.ZERO, "No loan is outstanding");
        BigDecimal interestDue = cents(loan.interestDue);
        BigDecimal totalDue = loan.principal.add(interestDue);
        if (amount.compareTo(totalDue) > 0)
            return new Repayment(false, Money.ZERO, Money.ZERO, "Repayment exceeds the amount due");

        BigDecimal interest = amount.min(interestDue);
        BigDecimal principal = amount.subtract(interest);
        loan.interestDue = loan.interestDue.subtract(interest).max(BigDecimal.ZERO);
        loan.principal = loan.principal.subtract(principal).max(Money.ZERO);
        if (loan.principal.signum() == 0 && cents(loan.interestDue).signum() == 0) loans.remove(accountId);
        return new Repayment(true, principal, interest, "Repaid " + interest.toPlainString() + " interest and "
                + principal.toPlainString() + " principal");
    }

    public BigDecimal principalForBank(String bankId) {
        return loans.values().stream().filter(loan -> loan.bankId.equals(bankId))
                .map(loan -> loan.principal).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal interestForBank(String bankId) {
        return loans.values().stream().filter(loan -> loan.bankId.equals(bankId))
                .map(loan -> cents(loan.interestDue)).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal principalForBranch(String branchId) {
        return loans.values().stream().filter(loan -> loan.branchId.equals(branchId))
                .map(loan -> loan.principal).reduce(Money.ZERO, BigDecimal::add);
    }

    public BigDecimal interestForBranch(String branchId) {
        return loans.values().stream().filter(loan -> loan.branchId.equals(branchId))
                .map(loan -> cents(loan.interestDue)).reduce(Money.ZERO, BigDecimal::add);
    }

    public List<LoanView> loans() {
        return loans.values().stream().map(loan -> {
            BigDecimal interest = cents(loan.interestDue);
            return new LoanView(loan.accountId, loan.bankId, loan.branchId, loan.principal, interest,
                    loan.principal.add(interest));
        }).toList();
    }

    private static BigDecimal cents(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
