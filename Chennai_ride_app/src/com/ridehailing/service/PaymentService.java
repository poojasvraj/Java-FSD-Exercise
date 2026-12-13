package com.ridehailing.service;

import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.BankOutageSchedule;
import com.ridehailing.model.payment.CashPayment;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.payment.UpiPayment;
import com.ridehailing.model.payment.WalletPayment;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;

import java.time.LocalDateTime;
import java.util.Random;

/** Creates the right Payable for a method and collects through it, without ever asking which class it is. */
public class PaymentService {
    private final BankOutageSchedule outages;
    private final Random upiReferences;

    public PaymentService(BankOutageSchedule outages, long seed) {
        this.outages = outages;
        this.upiReferences = new Random(seed);
    }

    public Payable paymentFor(PaymentMethod method, Customer customer, Captain captain, LocalDateTime at) {
        return switch (method) {
            case UPI -> new UpiPayment(customer, outages, at, upiReferences);
            case CASH -> new CashPayment(captain);
            case WALLET -> new WalletPayment(customer);
        };
    }

    /** Dynamic dispatch: payable.pay() runs UPI, cash or wallet code depending on the object. */
    public PaymentStatus collect(Payable payable, Money amount) {
        try {
            return payable.pay(amount);
        } catch (RideHailingException e) {
            return PaymentStatus.FAILED;
        }
    }
}
