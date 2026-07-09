package com.eventiq.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.lead")
public class LeadProperties {

    private int paymentLockTtlMinutes = 10;
    private int disputeClaimWindowHours = 72;
    private int maxFreeRefundsPer30Days = 3;

    public int getPaymentLockTtlMinutes() {
        return paymentLockTtlMinutes;
    }

    public void setPaymentLockTtlMinutes(int paymentLockTtlMinutes) {
        this.paymentLockTtlMinutes = paymentLockTtlMinutes;
    }

    public int getDisputeClaimWindowHours() {
        return disputeClaimWindowHours;
    }

    public void setDisputeClaimWindowHours(int disputeClaimWindowHours) {
        this.disputeClaimWindowHours = disputeClaimWindowHours;
    }

    public int getMaxFreeRefundsPer30Days() {
        return maxFreeRefundsPer30Days;
    }

    public void setMaxFreeRefundsPer30Days(int maxFreeRefundsPer30Days) {
        this.maxFreeRefundsPer30Days = maxFreeRefundsPer30Days;
    }
}
