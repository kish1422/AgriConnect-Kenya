package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.StaffDuty
import com.example.data.firestore.StaffMemberDoc
import com.example.data.firestore.UserAccountDoc
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminStaffContent(
    superAdminEmail: String,
    staffMembers: List<StaffMemberDoc>,
    signedInUsers: List<UserAccountDoc>,
    isBusy: Boolean,
    onAppointOrUpdateStaff: (
        uid: String,
        email: String,
        displayName: String,
        jobTitle: String,
        duties: Set<StaffDuty>,
        active: Boolean,
        isExisting: Boolean,
    ) -> Unit,
    onToggleStaffActive: (StaffMemberDoc, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showFormDialog by remember { mutableStateOf(false) }
    var editingExisting by remember { mutableStateOf(false) }
    var targetUid by remember { mutableStateOf("") }
    var targetEmail by remember { mutableStateOf("") }
    var targetName by remember { mutableStateOf("") }
    var targetTitle by remember { mutableStateOf("Operations Staff") }
    var selectedDuties by remember { mutableStateOf<Set<StaffDuty>>(emptySet()) }
    var targetActive by remember { mutableStateOf(true) }

    val existingUids = remember(staffMembers) { staffMembers.map { it.uid.ifBlank { it.id } }.toSet() }
    val candidates = remember(signedInUsers, existingUids, superAdminEmail) {
        signedInUsers.filter {
            it.userId.isNotBlank() &&
                it.userId !in existingUids &&
                !it.email.equals(superAdminEmail, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Super Admin / CEO Duty-Locked Control",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Only you ($superAdminEmail) can appoint staff and change duties. Staff are locked out of every tab and database record outside their granted duties.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        Button(
            onClick = {
                editingExisting = false
                targetUid = ""
                targetEmail = ""
                targetName = ""
                targetTitle = "Operations Staff"
                selectedDuties = emptySet()
                targetActive = true
                showFormDialog = true
            },
            enabled = !isBusy,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("admin_add_staff_button"),
        ) {
            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Appoint Staff & Assign Duties")
        }

        if (candidates.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Signed-In Accounts Ready to Appoint", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Tap any account that has already signed in with Google to assign staff duties.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    candidates.take(10).forEach { user ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingExisting = false
                                    targetUid = user.userId
                                    targetEmail = user.email
                                    targetName = user.displayName
                                    targetTitle = "Operations Staff"
                                    selectedDuties = emptySet()
                                    targetActive = true
                                    showFormDialog = true
                                }
                                .testTag("appoint_candidate_${user.userId}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName.ifBlank { user.email }, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${user.email} • UID: ${user.userId.take(10)}…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "Assign",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (staffMembers.isEmpty()) {
            HonestNoticeBox(
                text = "No staff accounts assigned yet. Tap 'Appoint Staff & Assign Duties' after a staff member signs in with Google.",
                isWarning = false,
            )
        } else {
            staffMembers.forEach { staff ->
                val uid = staff.uid.ifBlank { staff.id }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, if (staff.active) MaterialTheme.colorScheme.outlineVariant else BelowCostRed.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_card_$uid"),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (staff.active) Icons.Rounded.Badge else Icons.Rounded.Block,
                                    contentDescription = null,
                                    tint = if (staff.active) FreshGreen else BelowCostRed,
                                )
                                Column {
                                    Text(staff.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${staff.jobTitle} • ${staff.email}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                color = if (staff.active) FreshGreenContainer else BelowCostBg,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = if (staff.active) "ACTIVE" else "SUSPENDED",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (staff.active) OnFreshGreenContainer else BelowCostRed,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        val duties = staff.parsedDuties
                        if (duties.isEmpty()) {
                            Text(
                                text = "No duties granted — this staff member is fully locked out.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BelowCostRed,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                duties.forEach { duty ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            text = duty.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = {
                                    editingExisting = true
                                    targetUid = uid
                                    targetEmail = staff.email
                                    targetName = staff.displayName
                                    targetTitle = staff.jobTitle
                                    selectedDuties = staff.parsedDuties
                                    targetActive = staff.active
                                    showFormDialog = true
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_staff_duties_$uid"),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Edit Duties")
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (staff.active) "Active" else "Locked",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                Switch(
                                    checked = staff.active,
                                    onCheckedChange = { onToggleStaffActive(staff, it) },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("toggle_staff_active_$uid"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        AlertDialog(
            onDismissRequest = { showFormDialog = false },
            title = {
                Text(if (editingExisting) "Update Staff Duties" else "Appoint Staff & Lock Duties")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetUid,
                        onValueChange = { if (!editingExisting) targetUid = it },
                        enabled = !editingExisting,
                        label = { Text("Staff Firebase User UID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_uid_input"),
                    )
                    OutlinedTextField(
                        value = targetName,
                        onValueChange = { targetName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_name_input"),
                    )
                    OutlinedTextField(
                        value = targetEmail,
                        onValueChange = { targetEmail = it },
                        label = { Text("Google Sign-In Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_email_input"),
                    )
                    OutlinedTextField(
                        value = targetTitle,
                        onValueChange = { targetTitle = it },
                        label = { Text("Job Title (e.g. Dispatch Officer)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_title_input"),
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Granted Duties (all others stay LOCKED):", style = MaterialTheme.typography.labelLarge)
                    StaffDuty.entries.forEach { duty ->
                        val checked = duty in selectedDuties
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    selectedDuties = if (checked) selectedDuties - duty else selectedDuties + duty
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedDuties = if (isChecked) selectedDuties + duty else selectedDuties - duty
                                },
                                modifier = Modifier.testTag("staff_duty_checkbox_${duty.name}"),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(duty.displayLabel, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                Text(
                                    duty.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Account Active", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = targetActive,
                            onCheckedChange = { targetActive = it },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAppointOrUpdateStaff(
                            targetUid,
                            targetEmail,
                            targetName,
                            targetTitle,
                            selectedDuties,
                            targetActive,
                            editingExisting,
                        )
                        showFormDialog = false
                    },
                    enabled = !isBusy && targetUid.trim().length >= 4 && targetName.trim().length >= 2 && targetEmail.contains("@"),
                    modifier = Modifier.testTag("save_staff_duties_button"),
                ) {
                    Text("Save Duties")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFormDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
