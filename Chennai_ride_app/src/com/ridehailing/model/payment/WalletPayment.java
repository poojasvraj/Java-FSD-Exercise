package com.ridehailing.model.payment;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Customer;

import java.util.Objects;

/** Pays from the in-app wallet. Narrows Payable's exception to the one thing that can go wrong: a low balance. */
public final class WalletPayment extends OneTimePayment {
    private final Customer payer;

    public WalletPayment(Customer payer) {
        super(PaymentMethod.WALLET);
        this.payer = Objects.requireNonNull(payer, "payer");
    }

    @Override
    public PaymentStatus pay(Money amount) throws InsufficientWalletBalanceException {
        startAttempt(amount);
        try {
            payer.debitWallet(amount);
        } catch (InsufficientWalletBalanceException e) {
            fail(e.getMessage());
            throw e;
        }
        return succeed(amount + " paid from wallet, balance now " + payer.getWalletBalance());
    }
}
