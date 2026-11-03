package com.banksim.engine;

import com.banksim.domain.model.CustomerPriority;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static com.banksim.engine.SimulationEngine.*;
import static org.junit.jupiter.api.Assertions.*;

class LoanAccountingTest {
    private static BigDecimal money(String value) { return new BigDecimal(value); }

    private static SimulationEngine engine(BigDecimal annualRate) {
        return new SimulationEngine(Config.defaults().toBuilder()
                .meanInterarrival(1).meanService(1).customers(0)
                .annualLoanInterestRate(annualRate).tellerCostPerHour(money("0.00")).build());
    }

    @Test void issuanceCreditsTheBorrowerAndBalancesTheBank() {
        var engine = engine(money("0.00"));
        engine.schedule(Operation.LOAN_ISSUANCE, "ATL-01", null, money("5000.00"), 0, 1,
                CustomerPriority.STANDARD, "ATL-B1");
        engine.runToCompletion();

        var account = engine.accounts().stream().filter(a -> a.id().equals("ATL-01")).findFirst().orElseThrow();
        var bank = engine.banks().stream().filter(b -> b.id().equals("ATL")).findFirst().orElseThrow();
        assertEquals(money("6000.00"), account.balance());
        assertEquals(money("5000.00"), engine.loans().getFirst().principal());
        assertEquals(money("7000.00"), bank.totalAssets());
        assertEquals(money("7000.00"), bank.totalLiabilities());
        assertEquals(money("0.00"), bank.equity());
        assertEquals(money("1000.00"), engine.audit().getFirst().receipt().sourceBefore());
        assertEquals(money("6000.00"), engine.audit().getFirst().receipt().sourceAfter());
    }

    @Test void interestAccruesOnPrincipalAndRepaymentPaysInterestFirst() {
        var engine = engine(money("1.00"));
        engine.schedule(Operation.LOAN_ISSUANCE, "ATL-01", null, money("1000.00"), 0, 1,
                CustomerPriority.STANDARD, "ATL-B1");
        engine.runToCompletion();
        engine.schedule(Operation.LOAN_REPAYMENT, "ATL-01", null, money("150.00"), 52561, 1,
                CustomerPriority.STANDARD, "ATL-B2");
        engine.runToCompletion();

        var receipt = engine.audit().getLast().receipt();
        var loan = engine.loans().getFirst();
        var bank = engine.banks().stream().filter(b -> b.id().equals("ATL")).findFirst().orElseThrow();
        assertTrue(receipt.accepted());
        assertEquals(money("100.00"), receipt.interestSettled());
        assertEquals(money("50.00"), receipt.principalSettled());
        assertEquals(money("1850.00"), receipt.sourceAfter());
        assertEquals(money("950.00"), loan.principal());
        assertEquals(money("0.00"), loan.interestDue());
        assertEquals(money("100.00"), bank.interestRevenue());
        assertEquals(bank.profitLoss(), bank.equity());
    }

    @Test void differentIssuingBranchAndExcessRepaymentAreRejectedWithoutPosting() {
        var engine = engine(money("0.00"));
        engine.schedule(Operation.LOAN_ISSUANCE, "ATL-01", null, money("1000.00"), 0, 1,
                CustomerPriority.STANDARD, "ATL-B1");
        engine.runToCompletion();
        engine.schedule(Operation.LOAN_ISSUANCE, "ATL-01", null, money("500.00"), 1, 1,
                CustomerPriority.STANDARD, "ATL-B2");
        engine.schedule(Operation.LOAN_REPAYMENT, "ATL-01", null, money("1500.00"), 2, 1,
                CustomerPriority.STANDARD, "ATL-B1");
        engine.runToCompletion();

        assertEquals(2, engine.metrics().rejected());
        assertEquals(money("2000.00"), engine.accounts().getFirst().balance());
        assertEquals(money("1000.00"), engine.loans().getFirst().principal());
        assertTrue(engine.audit().stream().skip(1).allMatch(audit ->
                !audit.receipt().accepted() && audit.receipt().sourceBefore().equals(audit.receipt().sourceAfter())));
    }
}
