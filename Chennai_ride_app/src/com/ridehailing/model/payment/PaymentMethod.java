package com.ridehailing.model.payment;

/** How a customer pays. */
public enum PaymentMethod {
    UPI("UPI"),
    CASH("Cash"),
    WALLET("Wallet");

    private final String label;

    PaymentMethod(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
