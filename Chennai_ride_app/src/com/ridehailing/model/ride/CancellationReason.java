package com.ridehailing.model.ride;

/** Why a ride was cancelled, and which party is allowed to give that reason. */
public enum CancellationReason {
    CUSTOMER_CHANGED_PLANS("customer cancelled", Party.CUSTOMER),
    CUSTOMER_NO_SHOW("customer no-show", Party.CAPTAIN),
    OTP_FAILED("three wrong OTPs", Party.SYSTEM),
    NO_CAPTAIN_AVAILABLE("no captain available", Party.SYSTEM);

    /** Who cancels. */
    public enum Party { CUSTOMER, CAPTAIN, SYSTEM }

    private final String label;
    private final Party allowedParty;

    CancellationReason(String label, Party allowedParty) {
        this.label = label;
        this.allowedParty = allowedParty;
    }

    public String getLabel() {
        return label;
    }

    public Party getAllowedParty() {
        return allowedParty;
    }

    public boolean canBeUsedBy(Party party) {
        return allowedParty == party;
    }
}
