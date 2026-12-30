package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.firestore.BackendIntegration
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.IntegrationConfigDoc
import com.example.data.firestore.PlatformConfigDoc
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberBorder
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen

@Composable
fun AdminPlatformControlContent(
    platformConfig: PlatformConfigDoc,
    integrationConfigs: Map<String, IntegrationConfigDoc>,
    isBusy: Boolean,
    onToggleLiveMode: (Boolean) -> Unit,
    onToggleSmsNotifications: (Boolean) -> Unit = {},
    paymentConfig: CompanyPaymentConfigDoc = CompanyPaymentConfigDoc(),
    onSavePaymentConfig: (String, String, String, String, String, String, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSaveVaultEndpoint: (String) -> Unit,
    onSaveIntegration: (
        integration: BackendIntegration,
        environment: String,
        provider: String,
        enabled: Boolean,
        metadata: Map<String, String>,
        secrets: Map<String, String>,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingModeToggle by remember { mutableStateOf<Boolean?>(null) }
    var vaultUrlInput by remember(platformConfig.vaultEndpointUrl) {
        mutableStateOf(platformConfig.vaultEndpointUrl)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. MASTER DEMO MODE <-> LIVE MODE SWITCH
        Surface(
            color = if (platformConfig.liveModeEnabled) {
                FreshGreen.copy(alpha = 0.08f)
            } else {
                DemoAmberBg
            },
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(
                1.5.dp,
                if (platformConfig.liveModeEnabled) FreshGreen else DemoAmberBorder,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("platform_mode_card"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = if (platformConfig.liveModeEnabled) FreshGreen else DemoAmberText,
                        )
                        Column {
                            Text(
                                text = if (platformConfig.liveModeEnabled) {
                                    "LIVE MODE ACTIVE"
                                } else {
                                    "DEMO PREVIEW MODE ACTIVE"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (platformConfig.liveModeEnabled) FreshGreen else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (platformConfig.liveModeEnabled) {
                                    "All DEMO listings, banners, and demo notices are completely hidden from buyers and farmers."
                                } else {
                                    "Sample DEMO listings and banners are visible on the homepage."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = platformConfig.liveModeEnabled,
                        onCheckedChange = { target -> pendingModeToggle = target },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("super_admin_live_mode_switch"),
                    )
                }

                if (!platformConfig.liveModeEnabled) {
                    Text(
                        text = "Before switching LIVE ON, publish at least one real product from Admin → Stock & Pricing so buyers see real stock immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Note: PDF invoices remain labeled 'NOT AN eTIMS TAX INVOICE' until live KRA eTIMS integration is configured and verified on the server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 1b. SUPER ADMIN EMAIL-FIRST / SMS ORDER NOTIFICATION SWITCH
        SuperAdminSmsToggleCard(
            smsEnabled = platformConfig.smsNotificationsEnabled,
            isBusy = isBusy,
            onToggleSms = onToggleSmsNotifications,
        )

        // 1c. SUPER ADMIN COMPANY BANK & M-PESA PAYBILL DETAILS
        SuperAdminBankDetailsCard(
            config = paymentConfig,
            isBusy = isBusy,
            onSave = onSavePaymentConfig,
        )

        // 2. ZERO-TRUST BACKEND SECRET VAULT ENDPOINT
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Backend API Keys & Secret Vault",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Super Admin only • Write-only encrypted storage",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                HonestNoticeBox(
                    text = "Security guarantee: Secret API keys are NEVER saved in this phone app or readable in Firestore. When you connect the deployed saveIntegrationSecret Cloud Function URL below, keys are sent straight over HTTPS into Google Cloud Secret Manager and read only by the backend server.",
                    isWarning = platformConfig.vaultEndpointUrl.isBlank(),
                )

                OutlinedTextField(
                    value = vaultUrlInput,
                    onValueChange = { vaultUrlInput = it },
                    label = { Text("Vault Cloud Function HTTPS URL") },
                    placeholder = { Text("https://REGION-PROJECT.cloudfunctions.net/saveIntegrationSecret") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_endpoint_url_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusChip(
                        label = if (platformConfig.vaultEndpointUrl.isNotBlank()) {
                            "Vault URL Connected"
                        } else {
                            "Not Connected Yet"
                        },
                        positive = platformConfig.vaultEndpointUrl.isNotBlank(),
                    )
                    Button(
                        onClick = { onSaveVaultEndpoint(vaultUrlInput) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("save_vault_endpoint_button"),
                    ) {
                        Text("Save URL")
                    }
                }
            }
        }

        // 3. INDIVIDUAL BACKEND INTEGRATION KEY CARDS
        BackendIntegration.entries.forEach { integration ->
            IntegrationSecretCard(
                integration = integration,
                existing = integrationConfigs[integration.id],
                vaultConnected = platformConfig.vaultEndpointUrl.isNotBlank(),
                isBusy = isBusy,
                onSave = onSaveIntegration,
            )
        }
    }

    val targetMode = pendingModeToggle
    if (targetMode != null) {
        AlertDialog(
            onDismissRequest = { pendingModeToggle = null },
            title = {
                Text(
                    if (targetMode) "Switch Platform to LIVE MODE?" else "Switch Back to DEMO MODE?"
                )
            },
            text = {
                Text(
                    if (targetMode) {
                        "All sample DEMO products, the homepage DEMO banner, and demo notices will be removed for all users right away. Buyers will see only real admin-published products."
                    } else {
                        "Sample DEMO listings and preview notices will reappear across the homepage alongside live items."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onToggleLiveMode(targetMode)
                        pendingModeToggle = null
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (targetMode) FreshGreen else BelowCostRed,
                    ),
                    modifier = Modifier.testTag("confirm_platform_mode_button"),
                ) {
                    Text(if (targetMode) "Turn ON Live Mode" else "Switch to Demo Mode")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingModeToggle = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun IntegrationSecretCard(
    integration: BackendIntegration,
    existing: IntegrationConfigDoc?,
    vaultConnected: Boolean,
    isBusy: Boolean,
    onSave: (
        integration: BackendIntegration,
        environment: String,
        provider: String,
        enabled: Boolean,
        metadata: Map<String, String>,
        secrets: Map<String, String>,
    ) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var environment by remember(existing?.environment) {
        mutableStateOf(existing?.environment?.ifBlank { "SANDBOX" } ?: "SANDBOX")
    }
    var provider by remember(existing?.provider) {
        mutableStateOf(existing?.provider?.ifBlank { integration.defaultProvider } ?: integration.defaultProvider)
    }
    var enabled by remember(existing?.enabled) { mutableStateOf(existing?.enabled ?: false) }

    val meta = existing?.metadata.orEmpty()
    var shortcode by remember(meta) { mutableStateOf(meta["shortcode"]?.toString().orEmpty()) }
    var bankName by remember(meta) { mutableStateOf(meta["bankName"]?.toString().orEmpty()) }
    var callbackUrl by remember(meta) { mutableStateOf(meta["callbackUrl"]?.toString().orEmpty()) }
    var tin by remember(meta) { mutableStateOf(meta["tin"]?.toString().orEmpty()) }
    var branchId by remember(meta) { mutableStateOf(meta["branchId"]?.toString().orEmpty()) }
    var senderEmail by remember(meta) { mutableStateOf(meta["senderEmail"]?.toString().orEmpty()) }
    var ceoEmail by remember(meta) { mutableStateOf(meta["ceoEmail"]?.toString().orEmpty()) }
    var smsUsername by remember(meta) { mutableStateOf(meta["username"]?.toString().orEmpty()) }
    var smsSenderId by remember(meta) { mutableStateOf(meta["senderId"]?.toString().orEmpty()) }

    val secretDrafts = remember(integration.id) { mutableStateMapOf<String, String>() }
    val secretVisible = remember(integration.id) { mutableStateMapOf<String, Boolean>() }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("integration_card_${integration.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(text = integration.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = integration.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StatusChip(
                    label = if (existing?.secretStoredInVault == true) "Keys in Vault" else "Not Set",
                    positive = existing?.secretStoredInVault == true,
                )
            }

            if (existing?.lastFourHints?.isNotEmpty() == true) {
                Text(
                    text = "Stored hints: " + existing.lastFourHints.entries.joinToString(" • ") { "${it.key}=${it.value}" },
                    style = MaterialTheme.typography.labelSmall,
                    color = FreshGreen,
                )
            }

            OutlinedButton(
                onClick = { expanded = !expanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_integration_${integration.id}"),
            ) {
                Text(if (expanded) "Hide Credentials Form" else "Configure Settings & API Keys")
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Environment toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Environment:", style = MaterialTheme.typography.labelMedium)
                    FilterChip(
                        selected = environment == "SANDBOX",
                        onClick = { environment = "SANDBOX" },
                        label = { Text("SANDBOX") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    FilterChip(
                        selected = environment == "PRODUCTION",
                        onClick = { environment = "PRODUCTION" },
                        label = { Text("PRODUCTION") },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }

                // Provider options
                if (integration.providerOptions.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        integration.providerOptions.forEach { option ->
                            FilterChip(
                                selected = provider == option,
                                onClick = { provider = option },
                                label = { Text(option.replace("_", " ")) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }

                // Non-secret integration fields
                when (integration) {
                    BackendIntegration.DARAJA -> {
                        OutlinedTextField(
                            value = shortcode,
                            onValueChange = { shortcode = it },
                            label = { Text("Paybill Shortcode") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = callbackUrl,
                            onValueChange = { callbackUrl = it },
                            label = { Text("Callback HTTPS URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BackendIntegration.BANK_WEBHOOK -> {
                        OutlinedTextField(
                            value = bankName,
                            onValueChange = { bankName = it },
                            label = { Text("Bank / Payment Provider Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BackendIntegration.KRA_ETIMS -> {
                        OutlinedTextField(
                            value = tin,
                            onValueChange = { tin = it },
                            label = { Text("KRA PIN / TIN") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = branchId,
                            onValueChange = { branchId = it },
                            label = { Text("Branch / Control Unit ID (e.g., 00)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = callbackUrl,
                            onValueChange = { callbackUrl = it },
                            label = { Text("eTIMS Base API URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BackendIntegration.EMAIL_REPORTS -> {
                        OutlinedTextField(
                            value = senderEmail,
                            onValueChange = { senderEmail = it },
                            label = { Text("From Email (e.g., reports@agriconnect.co.ke)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = ceoEmail,
                            onValueChange = { ceoEmail = it },
                            label = { Text("CEO Recipient Email") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BackendIntegration.SMS_ALERTS -> {
                        OutlinedTextField(
                            value = smsUsername,
                            onValueChange = { smsUsername = it },
                            label = { Text("Africa's Talking Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = smsSenderId,
                            onValueChange = { smsSenderId = it },
                            label = { Text("Sender ID (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Write-only masked secret inputs
                integration.secretFields.forEach { spec ->
                    val visible = secretVisible[spec.envKey] == true
                    OutlinedTextField(
                        value = secretDrafts[spec.envKey].orEmpty(),
                        onValueChange = { secretDrafts[spec.envKey] = it },
                        label = { Text("${spec.label} (write-only)") },
                        placeholder = {
                            Text(
                                existing?.lastFourHints?.get(spec.envKey)?.let { "Saved: $it — enter new value to rotate" }
                                    ?: "Enter secret to send to backend vault"
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { secretVisible[spec.envKey] = !visible }) {
                                Icon(
                                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (visible) "Hide secret" else "Show secret",
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("secret_input_${spec.envKey}"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Mark integration enabled",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                    )
                }

                Button(
                    onClick = {
                        val metadata = buildMap {
                            when (integration) {
                                BackendIntegration.DARAJA -> {
                                    put("shortcode", shortcode)
                                    put("callbackUrl", callbackUrl)
                                }
                                BackendIntegration.BANK_WEBHOOK -> put("bankName", bankName)
                                BackendIntegration.KRA_ETIMS -> {
                                    put("tin", tin)
                                    put("branchId", branchId)
                                    put("callbackUrl", callbackUrl)
                                }
                                BackendIntegration.EMAIL_REPORTS -> {
                                    put("senderEmail", senderEmail)
                                    put("ceoEmail", ceoEmail)
                                }
                                BackendIntegration.SMS_ALERTS -> {
                                    put("username", smsUsername)
                                    put("senderId", smsSenderId)
                                }
                            }
                        }
                        val secretsCopy = secretDrafts.toMap()
                        onSave(integration, environment, provider, enabled, metadata, secretsCopy)
                        // Immediately wipe plaintext secrets from UI memory after submitting
                        secretDrafts.clear()
                        secretVisible.clear()
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("save_integration_${integration.id}"),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (vaultConnected) "Save & Send Keys to Backend Vault" else "Save Non-Secret Settings"
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, positive: Boolean) {
    Surface(
        color = if (positive) FreshGreen.copy(alpha = 0.14f) else DemoAmberBg,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (positive) FreshGreen else DemoAmberText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SuperAdminBankDetailsCard(
    config: CompanyPaymentConfigDoc,
    isBusy: Boolean,
    onSave: (
        paybillNumber: String,
        paybillAccountName: String,
        bankName: String,
        bankAccountName: String,
        bankAccountNumber: String,
        bankBranch: String,
        depositPercentInput: String,
        darajaSandboxMode: Boolean,
    ) -> Unit,
) {
    var bankName by remember(config.bankName) { mutableStateOf(config.bankName) }
    var bankAccountName by remember(config.bankAccountName) { mutableStateOf(config.bankAccountName) }
    var bankAccountNumber by remember(config.bankAccountNumber) { mutableStateOf(config.bankAccountNumber) }
    var bankBranch by remember(config.bankBranch) { mutableStateOf(config.bankBranch) }
    var paybillNumber by remember(config.paybillNumber) { mutableStateOf(config.paybillNumber) }
    var paybillAccountName by remember(config.paybillAccountName) { mutableStateOf(config.paybillAccountName) }
    var depositPct by remember(config.defaultDepositPercent) { mutableStateOf(config.defaultDepositPercent.toInt().toString()) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.5.dp, DemoAmberBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("super_admin_bank_details_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Company Bank & M-Pesa Paybill Details",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Shown automatically on Checkout, Invoices & Official Receipts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusChip(
                    label = if (config.bankAccountNumber.isNotBlank()) "Saved Live" else "Setup Needed",
                    positive = config.bankAccountNumber.isNotBlank(),
                )
            }

            OutlinedTextField(
                value = bankName,
                onValueChange = { bankName = it },
                label = { Text("Bank Name *") },
                placeholder = { Text("e.g. Equity Bank Kenya") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sa_bank_name_input"),
            )
            OutlinedTextField(
                value = bankAccountName,
                onValueChange = { bankAccountName = it },
                label = { Text("Account Name *") },
                placeholder = { Text("AgriConnect Kenya Ltd") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sa_bank_account_name_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = bankAccountNumber,
                    onValueChange = { bankAccountNumber = it },
                    label = { Text("Account No. *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("sa_bank_account_number_input"),
                )
                OutlinedTextField(
                    value = bankBranch,
                    onValueChange = { bankBranch = it },
                    label = { Text("Branch *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("sa_bank_branch_input"),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = paybillNumber,
                    onValueChange = { paybillNumber = it },
                    label = { Text("M-Pesa Paybill (Leave blank until ready)") },
                    placeholder = { Text("Enter your Paybill number") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("sa_paybill_input"),
                )
                OutlinedTextField(
                    value = depositPct,
                    onValueChange = { depositPct = it },
                    label = { Text("Deposit %") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f),
                )
            }
            OutlinedTextField(
                value = paybillAccountName,
                onValueChange = { paybillAccountName = it },
                label = { Text("Paybill Account Name") },
                placeholder = { Text("e.g. AGRICONNECT KENYA") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sa_paybill_name_input"),
            )
            Button(
                enabled = !isBusy,
                onClick = {
                    onSave(
                        paybillNumber,
                        paybillAccountName,
                        bankName,
                        bankAccountName,
                        bankAccountNumber,
                        bankBranch,
                        depositPct.ifBlank { "50" },
                        config.darajaSandboxMode,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("sa_save_bank_details_button"),
            ) {
                Text("Save Bank & Paybill Details")
            }
        }
    }
}

