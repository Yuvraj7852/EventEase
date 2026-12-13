package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.config.PaymentProperties;
import com.incubyte.ticketbooking.dto.PaymentConfigResponse;
import com.incubyte.ticketbooking.dto.PaymentSettingsRequest;
import com.incubyte.ticketbooking.dto.PaymentSettingsResponse;
import com.incubyte.ticketbooking.entity.AppSetting;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.repository.AppSettingRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Pattern;

@Service
public class PaymentSettingsService {

    static final String KEY_UPI_ID = "upi_id";
    static final String KEY_UPI_PAYEE_NAME = "upi_payee_name";
    static final String KEY_UPI_ENABLED = "upi_enabled";
    static final String KEY_CASH_ENABLED = "cash_enabled";
    private static final Pattern UPI_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$");

    private final AppSettingRepository appSettingRepository;
    private final PaymentProperties paymentProperties;

    public PaymentSettingsService(AppSettingRepository appSettingRepository, PaymentProperties paymentProperties) {
        this.appSettingRepository = appSettingRepository;
        this.paymentProperties = paymentProperties;
    }

    // Seed UPI settings from environment variables on first start when app_settings is empty.
    @PostConstruct
    void seedDefaultsIfEmpty() {
        if (appSettingRepository.count() > 0) {
            return;
        }
        String envUpiId = paymentProperties.getUpiId();
        String envPayeeName = paymentProperties.getUpiPayeeName();
        if (!envUpiId.isBlank() && UPI_ID_PATTERN.matcher(envUpiId).matches()) {
            appSettingRepository.save(new AppSetting(KEY_UPI_ID, envUpiId));
            appSettingRepository.save(new AppSetting(KEY_UPI_ENABLED, "true"));
            if (!envPayeeName.isBlank()) {
                String trimmedName = envPayeeName.length() > 100 ? envPayeeName.substring(0, 100) : envPayeeName;
                appSettingRepository.save(new AppSetting(KEY_UPI_PAYEE_NAME, trimmedName));
            }
        }
        appSettingRepository.save(new AppSetting(KEY_CASH_ENABLED, "true"));
    }

    @Transactional(readOnly = true)
    public PaymentConfigResponse getConfig() {
        if (!paymentProperties.isEnabled()) {
            return new PaymentConfigResponse(false, false, "", "", false, false, "NONE", "", "DISABLED");
        }
        String upiId = getSetting(KEY_UPI_ID);
        String payeeName = getSetting(KEY_UPI_PAYEE_NAME);
        boolean upiEnabled = isUpiConfigured();
        boolean cashEnabled = isCashEnabled();
        boolean gatewayEnabled = paymentProperties.isRazorpayConfigured();
        String gatewayProvider = gatewayEnabled ? "RAZORPAY" : "NONE";
        String gatewayKeyId = gatewayEnabled ? paymentProperties.getRazorpayKeyId() : "";
        String verificationMode = gatewayEnabled ? "GATEWAY_AND_MANUAL_UPI" : "MANUAL_VERIFICATION";

        return new PaymentConfigResponse(
                true, upiEnabled, upiId, payeeName,
                cashEnabled, gatewayEnabled, gatewayProvider, gatewayKeyId, verificationMode);
    }

    @Transactional(readOnly = true)
    public boolean isUpiConfigured() {
        String upiId = getSetting(KEY_UPI_ID);
        if (upiId.isBlank()) {
            return false;
        }
        String flag = getSetting(KEY_UPI_ENABLED);
        return !"false".equalsIgnoreCase(flag);
    }

    @Transactional(readOnly = true)
    public boolean isCashEnabled() {
        String flag = getSetting(KEY_CASH_ENABLED);
        return !"false".equalsIgnoreCase(flag);
    }

    @Transactional(readOnly = true)
    public PaymentSettingsResponse getSettings() {
        return new PaymentSettingsResponse(
                getSetting(KEY_UPI_ID),
                getSetting(KEY_UPI_PAYEE_NAME),
                isUpiConfigured(),
                isCashEnabled(),
                paymentProperties.isRazorpayConfigured());
    }

    @Transactional
    public PaymentSettingsResponse updateSettings(PaymentSettingsRequest request) {
        String upiId = request.upiId() == null ? "" : request.upiId().trim();
        String payeeName = request.payeeName() == null ? "" : request.payeeName().trim();
        boolean upiEnabled = request.upiEnabled() != null ? request.upiEnabled() : true;
        boolean cashEnabled = request.cashEnabled() != null ? request.cashEnabled() : isCashEnabled();

        if (upiEnabled || !upiId.isBlank()) {
            if (!UPI_ID_PATTERN.matcher(upiId).matches()) {
                throw new BadRequestException("Invalid UPI ID format (expected something like name@bank)");
            }
            if (payeeName.isBlank() || payeeName.length() > 100) {
                throw new BadRequestException("Payee name is required and must be at most 100 characters");
            }
        } else if (payeeName.length() > 100) {
            throw new BadRequestException("Payee name must be at most 100 characters");
        }

        saveSetting(KEY_UPI_ID, upiId);
        saveSetting(KEY_UPI_PAYEE_NAME, payeeName);
        saveSetting(KEY_UPI_ENABLED, String.valueOf(upiEnabled && !upiId.isBlank()));
        saveSetting(KEY_CASH_ENABLED, String.valueOf(cashEnabled));

        return new PaymentSettingsResponse(
                upiId,
                payeeName,
                upiEnabled && !upiId.isBlank(),
                cashEnabled,
                paymentProperties.isRazorpayConfigured());
    }

    private String getSetting(String key) {
        return appSettingRepository.findById(key)
                .map(AppSetting::getSettingValue)
                .map(String::trim)
                .orElse("");
    }

    private void saveSetting(String key, String value) {
        AppSetting setting = appSettingRepository.findById(key)
                .orElseGet(() -> new AppSetting(key, value));
        setting.setSettingValue(value);
        appSettingRepository.save(setting);
    }
}
