package com.ridehailing.exception;

import com.ridehailing.model.common.Money;

/** The wallet cannot cover the amount. Nothing is debited. */
public class InsufficientWalletBalanceException extends RideHailingException {
    private final Money balance;
    private final Money required;

    public InsufficientWalletBalanceException(Money balance, Money required) {
        super("Wallet has " + balance + " but " + required + " is needed");
        this.balance = balance;
        this.required = required;
    }

    public Money getBalance() {
        return balance;
    }

    public Money getRequired() {
        return required;
    }
}
