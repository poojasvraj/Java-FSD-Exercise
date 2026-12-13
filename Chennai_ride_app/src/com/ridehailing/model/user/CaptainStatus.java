package com.ridehailing.model.user;

/** KYC_PENDING -> OFFLINE -> AVAILABLE <-> ON_RIDE */
public enum CaptainStatus {
    KYC_PENDING("KYC pending"),
    OFFLINE("Offline"),
    AVAILABLE("Available"),
    ON_RIDE("On a ride");

    private final String label;

    CaptainStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean canReceiveOffers() {
        return this == AVAILABLE;
    }
}
