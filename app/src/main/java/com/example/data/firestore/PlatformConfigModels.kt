package com.example.data.firestore

import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class PlatformConfigDoc(
    val liveModeEnabled: Boolean = true,
    val smsNotificationsEnabled: Boolean = false,
    val vaultEndpointUrl: String = "",
    val updatedAtMillis: Long = 0L,
    val updatedByUid: String = "",
    val updatedByEmail: String = "",
)

enum class BackendIntegration(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultProvider: String,
    val providerOptions: List<String>,
    val secretFields: List<SecretFieldSpec>,
    val envVarSummary: String,
) {
    DARAJA(
        id = "daraja",
        title = "Safaricom Daraja (M-Pesa Paybill)",
        subtitle = "Automated STK Push prompts & C2B payment callbacks using the order ID.",
        defaultProvider = "SAFARICOM_DARAJA",
        providerOptions = listOf("SAFARICOM_DARAJA"),
        secretFields = listOf(
            SecretFieldSpec("DARAJA_CONSUMER_KEY", "Consumer Key"),
            SecretFieldSpec("DARAJA_CONSUMER_SECRET", "Consumer Secret"),
            SecretFieldSpec("DARAJA_PASSKEY", "Lipa Na M-Pesa Passkey"),
        ),
        envVarSummary = "DARAJA_CONSUMER_KEY, DARAJA_CONSUMER_SECRET, DARAJA_PASSKEY",
    ),
    BANK_WEBHOOK(
        id = "bank_webhook",
        title = "Bank Account Auto-Sync (IPN Webhook)",
        subtitle = "HMAC-SHA256 verification for automatic bank deposit updates of any amount.",
        defaultProvider = "KCB_BUNI",
        providerOptions = listOf("KCB_BUNI", "EQUITY_JENGA", "COOP_CONNECT", "PESAPAL", "GENERIC_KENYA_BANK"),
        secretFields = listOf(
            SecretFieldSpec("BANK_WEBHOOK_SECRET", "Webhook HMAC Secret (min 32 chars)"),
        ),
        envVarSummary = "BANK_WEBHOOK_SECRET",
    ),
    KRA_ETIMS(
        id = "kra_etims",
        title = "KRA eTIMS (OSCU / VSCU)",
        subtitle = "Fiscal invoice signing. PDFs stay marked 'NOT AN eTIMS TAX INVOICE' until live.",
        defaultProvider = "KRA_ETIMS_OSCU",
        providerOptions = listOf("KRA_ETIMS_OSCU", "KRA_ETIMS_VSCU"),
        secretFields = listOf(
            SecretFieldSpec("ETIMS_CMC_KEY", "CMC / API Key"),
        ),
        envVarSummary = "ETIMS_CMC_KEY",
    ),
    EMAIL_REPORTS(
        id = "email_reports",
        title = "CEO Reports & Receipt Email",
        subtitle = "Nightly/monthly reports, tax schedules & receipts sent automatically.",
        defaultProvider = "RESEND",
        providerOptions = listOf("RESEND", "SENDGRID"),
        secretFields = listOf(
            SecretFieldSpec("RESEND_API_KEY", "Email Provider API Key"),
        ),
        envVarSummary = "RESEND_API_KEY",
    ),
    SMS_ALERTS(
        id = "sms_alerts",
        title = "SMS OTP & Order Alerts",
        subtitle = "Phone verification codes and Kenyan SMS notifications.",
        defaultProvider = "AFRICAS_TALKING",
        providerOptions = listOf("AFRICAS_TALKING"),
        secretFields = listOf(
            SecretFieldSpec("AT_API_KEY", "Africa's Talking API Key"),
        ),
        envVarSummary = "AT_API_KEY",
    );
}

data class SecretFieldSpec(
    val envKey: String,
    val label: String,
)

/**
 * Non-secret metadata ONLY. Plaintext API keys are NEVER stored in this document
 * or returned to the mobile app.
 */
@IgnoreExtraProperties
data class IntegrationConfigDoc(
    val integrationId: String = "",
    val environment: String = "SANDBOX",
    val provider: String = "",
    val enabled: Boolean = false,
    val secretStoredInVault: Boolean = false,
    val storedSecretKeys: List<String> = emptyList(),
    val lastFourHints: Map<String, String> = emptyMap(),
    val metadata: Map<String, Any> = emptyMap(),
    val updatedAtMillis: Long = 0L,
    val updatedByEmail: String = "",
)

sealed interface VaultSaveResult {
    data class SecretsStoredOnServer(val storedKeys: List<String>) : VaultSaveResult
    data class MetadataOnlyVaultNotConnected(val message: String) : VaultSaveResult
}
