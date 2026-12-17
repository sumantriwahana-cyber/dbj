package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.data.local.AppPermission
import com.example.data.local.StaffMemberEntity
import com.example.data.local.UserRole
import com.example.ui.theme.StatusPaidContainer
import com.example.ui.theme.StatusPaidGreen
import com.example.ui.viewmodel.RestaurantDashboardState

@Composable
fun AccessControlDialog(
    state: RestaurantDashboardState,
    onDismiss: () -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onUpsertStaffMember: (String?, String, String, UserRole, Boolean) -> Unit
) {
    var showAddStaffForm by remember { mutableStateOf(false) }
    var staffName by remember { mutableStateOf("") }
    var staffEmail by remember { mutableStateOf("") }
    var staffRole by remember { mutableStateOf(UserRole.KASIR) }

    val canManageRoles = AppPermission.MANAGE_ACCESS_ROLES in state.permissions

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null)
                Text("Hak Akses & Peran")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Level Aktif: ${state.activeRole.label}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.activeRole.description,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                if (state.isAccountOwner || canManageRoles) {
                    Text(
                        text = "Ganti Shift / Simulasi Peran",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UserRole.entries.forEach { role ->
                            FilterChip(
                                selected = state.activeRole == role,
                                onClick = { onSwitchRole(role) },
                                label = { Text(role.label) },
                                modifier = Modifier.testTag("switch_role_${role.name.lowercase()}")
                            )
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Izin Aktif (${state.permissions.size}/${AppPermission.entries.size})",
                    style = MaterialTheme.typography.labelLarge
                )
                state.permissions.forEach { perm ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = StatusPaidGreen,
                            modifier = Modifier.height(16.dp)
                        )
                        Text(text = perm.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Daftar Tim & Level", style = MaterialTheme.typography.labelLarge)
                    if (canManageRoles) {
                        OutlinedButton(
                            onClick = { showAddStaffForm = !showAddStaffForm },
                            modifier = Modifier.testTag("toggle_add_staff_button")
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Tambah Tim")
                        }
                    }
                }

                if (showAddStaffForm && canManageRoles) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = staffName,
                            onValueChange = { staffName = it },
                            label = { Text("Nama Staff") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = staffEmail,
                            onValueChange = { staffEmail = it },
                            label = { Text("Email Google Staff") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            UserRole.entries.filter { it != UserRole.OWNER }.forEach { role ->
                                FilterChip(
                                    selected = staffRole == role,
                                    onClick = { staffRole = role },
                                    label = { Text(role.label) }
                                )
                            }
                        }
                        Button(
                            enabled = staffName.isNotBlank(),
                            onClick = {
                                onUpsertStaffMember(null, staffName, staffEmail, staffRole, true)
                                staffName = ""
                                staffEmail = ""
                                showAddStaffForm = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Simpan Staff")
                        }
                    }
                }

                state.staffMembers.forEach { member ->
                    StaffMemberRow(member = member)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun StaffMemberRow(member: StaffMemberEntity) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(member.fullName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            if (member.email.isNotBlank()) {
                Text(member.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(color = StatusPaidContainer, shape = MaterialTheme.shapes.small) {
            Text(
                text = member.role.label,
                color = StatusPaidGreen,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
