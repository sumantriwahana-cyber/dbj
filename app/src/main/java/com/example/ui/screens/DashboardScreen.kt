package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppPermission
import com.example.data.local.ConflictResolutionChoice
import com.example.data.local.OrderStatus
import com.example.data.local.PaymentStatus
import com.example.data.local.ReminderType
import com.example.data.repository.SyncConflictResolver
import com.example.data.repository.SyncStateUi
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldBright
import com.example.ui.theme.MaroonDeep
import com.example.ui.theme.MaroonPrimary
import com.example.ui.theme.StatusAlertContainer
import com.example.ui.theme.StatusAlertRed
import com.example.ui.theme.StatusApproachingContainer
import com.example.ui.theme.StatusApproachingOrange
import com.example.ui.theme.StatusPaidGreen
import com.example.ui.viewmodel.RestaurantDashboardState
import java.text.NumberFormat
import java.util.Locale

@Composable
fun DashboardTab(
    state: RestaurantDashboardState,
    onSyncNow: () -> Unit,
    onOpenNewOrder: () -> Unit,
    onOpenOrders: () -> Unit,
    onOpenSalesReport: () -> Unit,
    onOpenAccessControl: () -> Unit,
    onResolveConflict: (String, ConflictResolutionChoice) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeOrders = state.orders.filter { !it.order.orderStatus.isTerminal }
    val processingCount = state.orders.count { it.order.orderStatus == OrderStatus.PROCESSING }
    val deliveryCount = state.orders.count { it.order.orderStatus == OrderStatus.OUT_FOR_DELIVERY }
    val totalRevenue = state.orders
        .filter { it.order.orderStatus != OrderStatus.CANCELLED }
        .sumOf { it.order.totalRupiah }
    val paidTotal = state.orders
        .filter { it.order.orderStatus != OrderStatus.CANCELLED }
        .sumOf { it.order.paidAmountRupiah }
    val unpaidOrdersCount = state.orders.count {
        it.order.orderStatus != OrderStatus.CANCELLED && it.order.paymentStatus != PaymentStatus.PAID
    }
    val h24Count = state.scheduledReminders.count { it.reminderType == ReminderType.H_24 }
    val h1Count = state.scheduledReminders.count { it.reminderType == ReminderType.H_1 }

    val canViewFinancials = AppPermission.VIEW_FINANCIALS in state.permissions
    val canViewSalesReport = AppPermission.VIEW_SALES_REPORT in state.permissions
    val canCreateOrder = AppPermission.CREATE_ORDER in state.permissions
    val canResolveConflict = AppPermission.RESOLVE_SYNC_CONFLICT in state.permissions

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            BrandHeroHeader(
                state = state,
                onSyncNow = onSyncNow,
                onOpenAccessControl = onOpenAccessControl
            )
        }

        if (state.conflictedOrders.isNotEmpty() && canResolveConflict) {
            items(state.conflictedOrders, key = { it.cloudId }) { conflictOrder ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = StatusAlertContainer),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusAlertRed)
                            Text(
                                text = "Konflik Sinkronisasi: ${conflictOrder.orderNumber}",
                                style = MaterialTheme.typography.titleMedium,
                                color = StatusAlertRed
                            )
                        }
                        Text(
                            text = "Perubahan offline pada pesanan ${conflictOrder.customerNameSnapshot} bentrok dengan versi server lebih baru.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onResolveConflict(conflictOrder.cloudId, ConflictResolutionChoice.KEEP_SERVER) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Pakai Server")
                            }
                            Button(
                                onClick = { onResolveConflict(conflictOrder.cloudId, ConflictResolutionChoice.MERGE) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Gabung")
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricGlassCard(
                    title = "Pesanan Aktif",
                    value = activeOrders.size.toString(),
                    subtitle = "${state.orders.size} total di Room",
                    accentColor = MaroonPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (canViewFinancials) {
                    MetricGlassCard(
                        title = "Omzet Terdata",
                        value = formatRupiah(totalRevenue),
                        subtitle = "Terbayar ${formatRupiah(paidTotal)}",
                        accentColor = StatusPaidGreen,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    MetricGlassCard(
                        title = "Antrean Produksi",
                        value = "$processingCount Diproses",
                        subtitle = "$deliveryCount sedang dikirim",
                        accentColor = StatusApproachingOrange,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricGlassCard(
                    title = "Pengingat WIB",
                    value = "${h24Count + h1Count}",
                    subtitle = "H-24: $h24Count • H-1: $h1Count",
                    accentColor = StatusApproachingOrange,
                    modifier = Modifier.weight(1f)
                )
                MetricGlassCard(
                    title = if (canViewFinancials) "Belum Lunas" else "Status Sync",
                    value = if (canViewFinancials) unpaidOrdersCount.toString() else "${state.pendingOutboxCount} Antrean",
                    subtitle = "Antrean sync: ${state.pendingOutboxCount}",
                    accentColor = if (state.pendingOutboxCount > 0) StatusApproachingOrange else StatusPaidGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (canCreateOrder) {
                    Button(
                        onClick = onOpenNewOrder,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("quick_new_order_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Filled.AddShoppingCart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Tambah Pesanan")
                    }
                }
                OutlinedButton(
                    onClick = onOpenOrders,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("quick_view_orders_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Kelola Pesanan")
                }
            }
        }

        if (canViewSalesReport) {
            item {
                Card(
                    onClick = onOpenSalesReport,
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_sales_report_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = null,
                            tint = MaroonPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Laporan Penjualan Harian & Bulanan",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Lihat grafik omzet, status bayar, dan menu terlaris",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Jadwal Pengingat Otomatis (WIB)",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (state.scheduledReminders.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Belum ada pengingat aktif. Buat pesanan baru untuk menjadwalkan pengingat H-24 dan H-1 jam secara otomatis.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            items(state.scheduledReminders.take(5), key = { it.uniqueReminderKey }) { reminder ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = reminder.reminderType.label,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = SyncConflictResolver.formatWibDateTime(reminder.scheduledReminderTimeEpochMs),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = StatusApproachingContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "v${reminder.scheduleVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusApproachingOrange,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandHeroHeader(
    state: RestaurantDashboardState,
    onSyncNow: () -> Unit,
    onOpenAccessControl: () -> Unit
) {
    val isSyncing = state.syncState is SyncStateUi.Syncing
    val syncBadgeText = when {
        isSyncing -> "Menyinkronkan..."
        state.conflictedOrders.isNotEmpty() -> "${state.conflictedOrders.size} Konflik"
        state.pendingOutboxCount > 0 -> "${state.pendingOutboxCount} Menunggu Sync"
        else -> "Room ↔ Cloud Sinkron"
    }

    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(MaroonDeep, MaroonPrimary)
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_brand_logo),
                        contentDescription = "Logo Dapur Bumbu Jawa",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, GoldAccent, CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.settings.restaurantName,
                            style = MaterialTheme.typography.titleLarge,
                            color = GoldBright
                        )
                        Text(
                            text = state.settings.tagline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Surface(
                        onClick = onOpenAccessControl,
                        color = GoldBright.copy(alpha = 0.18f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("role_badge_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Filled.AdminPanelSettings,
                                contentDescription = "Level Akses",
                                tint = GoldBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = state.activeRole.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = GoldBright
                                )
                            } else {
                                Icon(
                                    imageVector = when {
                                        state.conflictedOrders.isNotEmpty() -> Icons.Filled.SyncProblem
                                        state.pendingOutboxCount > 0 -> Icons.Filled.CloudSync
                                        else -> Icons.Filled.CloudDone
                                    },
                                    contentDescription = null,
                                    tint = GoldBright,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = syncBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sync_now_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldBright,
                            contentColor = MaroonDeep
                        ),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sync Cloud", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricGlassCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun formatRupiah(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale("in", "ID"))
    return "Rp${formatter.format(amount)}"
}
