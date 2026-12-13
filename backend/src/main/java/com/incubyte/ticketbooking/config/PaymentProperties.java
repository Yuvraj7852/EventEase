package com.incubyte.ticketbooking.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PaymentProperties {

    private final boolean enabled;
    private final String upiId;
    private final String upiPayeeName;
    private final long upiHoldMinutes;
    private final long cashHoldHours;
    private final long verifyHoldHours;
    private final boolean expiryJobEnabled;
    private final String razorpayKeyId;
    private final String razorpayKeySecret;
    private final String razorpayWebhookSecret;

    public PaymentProperties() {
        this(false, "", "", 15, 24, 24, false, "", "", "");
    }

    public PaymentProperties(boolean enabled, String upiId, String upiPayeeName,
                             long upiHoldMinutes, long cashHoldHours,
                             long verifyHoldHours, boolean expiryJobEnabled) {
        this(enabled, upiId, upiPayeeName, upiHoldMinutes, cashHoldHours, verifyHoldHours, expiryJobEnabled, "", "", "");
    }

    @Autowired
    public PaymentProperties(
            @Value("${app.payments.enabled:true}") boolean enabled,
            @Value("${app.payments.upi-id:}") String upiId,
            @Value("${app.payments.upi-payee-name:}") String upiPayeeName,
            @Value("${app.payments.upi-hold-minutes:15}") long upiHoldMinutes,
            @Value("${app.payments.cash-hold-hours:24}") long cashHoldHours,
            @Value("${app.payments.verify-hold-hours:24}") long verifyHoldHours,
            @Value("${app.payments.expiry-job.enabled:true}") boolean expiryJobEnabled,
            @Value("${app.payments.razorpay.key-id:}") String razorpayKeyId,
            @Value("${app.payments.razorpay.key-secret:}") String razorpayKeySecret,
            @Value("${app.payments.razorpay.webhook-secret:}") String razorpayWebhookSecret) {
        this.enabled = enabled;
        this.upiId = upiId == null ? "" : upiId.trim();
        this.upiPayeeName = upiPayeeName == null ? "" : upiPayeeName.trim();
        this.upiHoldMinutes = upiHoldMinutes;
        this.cashHoldHours = cashHoldHours;
        this.verifyHoldHours = verifyHoldHours;
        this.expiryJobEnabled = expiryJobEnabled;
        this.razorpayKeyId = razorpayKeyId == null ? "" : razorpayKeyId.trim();
        this.razorpayKeySecret = razorpayKeySecret == null ? "" : razorpayKeySecret.trim();
        this.razorpayWebhookSecret = razorpayWebhookSecret == null ? "" : razorpayWebhookSecret.trim();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getUpiId() {
        return upiId;
    }

    public String getUpiPayeeName() {
        return upiPayeeName;
    }

    public long getUpiHoldMinutes() {
        return upiHoldMinutes;
    }

    public long getCashHoldHours() {
        return cashHoldHours;
    }

    public long getVerifyHoldHours() {
        return verifyHoldHours;
    }

    public boolean isExpiryJobEnabled() {
        return expiryJobEnabled;
    }

    public String getRazorpayKeyId() {
        return razorpayKeyId;
    }

    public String getRazorpayKeySecret() {
        return razorpayKeySecret;
    }

    public String getRazorpayWebhookSecret() {
        return razorpayWebhookSecret;
    }

    public boolean isRazorpayConfigured() {
        return !razorpayKeyId.isBlank() && !razorpayKeySecret.isBlank();
    }
}
