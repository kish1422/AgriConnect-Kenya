package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firestore.AdminEmailQueueDoc
import com.example.data.firestore.AdminReportSettingsDoc
import com.example.data.firestore.AdminReportSnapshotDoc
import com.example.data.firestore.TaxFilingDateDoc
import com.example.domain.analytics.TAX_DRAFT_DISCLAIMER
import com.example.domain.analytics.TaxSchedulePackage
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen

@Composable
fun TaxPrepSection(
    taxPackages: List<TaxSchedulePackage>,
    onExportCsv: (TaxSchedulePackage) -> Unit,
    onEmailReminder: (TaxSchedulePackage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HonestNoticeBox(
            text = "$TAX_DRAFT_DISCLAIMER. Schedules are prepared automatically 5 days before each admin-set filing date for your accountant to review. AgriConnect NEVER files taxes with KRA.",
            isWarning = true,
        )

        if (taxPackages.isEmpty()) {
            HonestNoticeBox(
                text = "No tax filing dates configured yet. Add your filing dates (e.g., VAT Monthly, Installment Tax, Annual Return) in Reports → Settings.",
                isWarning = false,
            )
        } else {
            taxPackages.forEach { pkg ->
                val accent = if (pkg.isPrepWindowActive) DemoAmberText else MaterialTheme.colorScheme.outlineVariant
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, accent),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pkg.filingLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Due ${pkg.dueDateIso} • Period ${pkg.periodLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (pkg.isPrepWindowActive) DemoAmberBg else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = when {
                                        pkg.daysUntilFiling < 0 -> "PAST (${pkg.daysUntilFiling}d)"
                                        pkg.isPrepWindowActive -> "PREP READY (T-${pkg.daysUntilFiling}d)"
                                        else -> "T-${pkg.daysUntilFiling} days"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (pkg.isPrepWindowActive) DemoAmberText else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Text(
                            text = "Sales Schedule: KSh ${KenyaFormatters.formatWholeKsh(pkg.netSalesKsh.toInt())} (${pkg.salesRows.size} orders, credit notes KSh ${pkg.totalCreditNotesKsh})",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Purchase Schedule: KSh ${KenyaFormatters.formatWholeKsh(pkg.totalPurchasesKsh.toInt())} (${pkg.purchaseRows.size} accepted farmer purchases)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Expense Schedule: KSh ${KenyaFormatters.formatWholeKsh(pkg.totalExpensesKsh.toInt())} (${pkg.expenseRows.size} batches)",
                            style = MaterialTheme.typography.bodySmall,
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onExportCsv(pkg) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_tax_csv_${pkg.dueDateIso}"),
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export CSV")
                            }
                            Button(
                                onClick = { onEmailReminder(pkg) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("email_tax_prep_${pkg.dueDateIso}"),
                            ) {
                                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Queue CEO")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportSettingsSection(
    adminEmail: String,
    settings: AdminReportSettingsDoc,
    savedReports: List<AdminReportSnapshotDoc>,
    emailQueue: List<AdminEmailQueueDoc>,
    isBusy: Boolean,
    onSaveSettings: (ceoEmail: String, eveningHourEat: Int, monthlyDay: Int, enabled: Boolean, taxDates: List<TaxFilingDateDoc>) -> Unit,
) {
    var ceoEmail by remember(settings.ceoEmail, adminEmail) {
        mutableStateOf(settings.ceoEmail.ifBlank { adminEmail })
    }
    var eveningHour by remember(settings.eveningReportHourEat) {
        mutableStateOf(settings.eveningReportHourEat.toString())
    }
    var monthlyDay by remember(settings.monthlyReportDay) {
        mutableStateOf(settings.monthlyReportDay.toString())
    }
    var autoEnabled by remember(settings.autoReportsEnabled) {
        mutableStateOf(settings.autoReportsEnabled)
    }

    val taxList = remember(settings.taxFilingDates) {
        mutableStateListOf<TaxFilingDateDoc>().apply { addAll(settings.taxFilingDates) }
    }
    var newTaxLabel by remember { mutableStateOf("") }
    var newTaxDate by remember { mutableStateOf("2027-01-20") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("CEO Report Schedule (Kenya Time)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = ceoEmail,
                    onValueChange = { ceoEmail = it },
                    label = { Text("CEO Email Address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().testTag("ceo_email_input"),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = eveningHour,
                        onValueChange = { eveningHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Evening Hour (EAT)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = monthlyDay,
                        onValueChange = { monthlyDay = it.filter(Char::isDigit).take(2) },
                        label = { Text("Monthly Day (1-28)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Automatic reports enabled", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoEnabled, onCheckedChange = { autoEnabled = it })
                }

                HorizontalDivider()
                Text("Tax Filing Dates (Prep 5 days before)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                taxList.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(item.dueDateIso, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { taxList.removeAt(idx) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove tax date")
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTaxLabel,
                        onValueChange = { newTaxLabel = it },
                        label = { Text("Filing Label (e.g. VAT)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f).testTag("tax_label_input"),
                    )
                    OutlinedTextField(
                        value = newTaxDate,
                        onValueChange = { newTaxDate = it },
                        label = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("tax_date_input"),
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (newTaxLabel.trim().length >= 2 && Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(newTaxDate.trim())) {
                            taxList.add(TaxFilingDateDoc(id = "tax_${System.currentTimeMillis()}", label = newTaxLabel.trim(), dueDateIso = newTaxDate.trim()))
                            newTaxLabel = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_tax_date_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Filing Date")
                }

                Button(
                    onClick = {
                        onSaveSettings(
                            ceoEmail,
                            eveningHour.toIntOrNull()?.coerceIn(0, 23) ?: 19,
                            monthlyDay.toIntOrNull()?.coerceIn(1, 28) ?: 1,
                            autoEnabled,
                            taxList.toList(),
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_report_settings_button"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Report & Tax Settings")
                }
            }
        }

        // Saved Reports & Email Queue Log
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Saved Reports (${savedReports.size}) & Email Queue (${emailQueue.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (savedReports.isEmpty() && emailQueue.isEmpty()) {
                    Text("No saved report snapshots or queued CEO emails yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    emailQueue.take(5).forEach { m ->
                        Text(
                            text = "• [${m.status}] ${m.subject} → ${m.recipientEmail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (m.status == "SENT") FreshGreen else DemoAmberText,
                        )
                    }
                    savedReports.take(5).forEach { r ->
                        Text("• ${r.title} (${r.emailStatus})", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
