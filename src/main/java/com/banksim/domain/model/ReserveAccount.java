package com.banksim.domain.model;

import java.math.BigDecimal;

/** A bank's reserve-settlement role, separate from its branch network. */
public sealed interface ReserveAccount permits Bank {
    String id();
    void recordCashDeposit(BigDecimal amount);
    void recordCashWithdrawal(BigDecimal amount);
    void transferReservesTo(ReserveAccount destination, BigDecimal amount);
    BigDecimal cashReserve();
    BigDecimal fundingShortfall();
}
