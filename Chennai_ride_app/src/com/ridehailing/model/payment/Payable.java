package com.ridehailing.model.payment;

import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Money;

/** Anything that can collect a fare. PaymentService calls pay() without knowing which class it has. */
public interface Payable {
    PaymentStatus pay(Money amount) throws RideHailingException;

    PaymentMethod method();

    PaymentStatus status();

    String resultMessage();
}
