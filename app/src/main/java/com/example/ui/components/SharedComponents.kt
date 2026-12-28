package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ConfirmationDoc
import com.example.model.ConfirmationStatus
import com.example.model.DietType
import com.example.model.OrderDoc
import com.example.model.OrderStatus
import com.example.model.ToolCallTrace
import com.example.ui.theme.CardamomSecondary
import com.example.ui.theme.EggGold
import com.example.ui.theme.JainAmber
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NonVegRed
import com.example.ui.theme.SpiceHot
import com.example.ui.theme.VegGreen
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DietBadge(diet: DietType, showLabel: Boolean = true, modifier: Modifier = Modifier) {
    val color = when (diet) {
        DietType.VEG -> VegGreen
        DietType.JAIN -> JainAmber
        DietType.EGGETARIAN -> EggGold
        DietType.NONVEG -> NonVegRed
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.semantics { contentDescription = "Diet: ${diet.label}" },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(14.dp)
                .border(1.5.dp, color, RoundedCornerShape(3.dp)),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
        if (showLabel) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = diet.label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
    }
}

@Composable
fun SpiceMeter(level: Int, modifier: Modifier = Modifier) {
    val clamped = level.coerceIn(0, 5)
    val label = when (clamped) {
        0 -> "Mild"
        1 -> "Gentle"
        2 -> "Medium"
        3 -> "Spicy"
        4 -> "Hot"
        else -> "Fiery"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.semantics { contentDescription = "Spice level: $label" },
    ) {
        if (clamped == 0) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            repeat(clamped) {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (clamped >= 3) SpiceHot else JainAmber,
                    modifier = Modifier.size(13.dp),
                )
            }
            Spacer(Modifier.width(3.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SafetyPill(
    text: String,
    isWarning: Boolean = false,
    isSuccess: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = when {
        isWarning -> MaterialTheme.colorScheme.errorContainer
        isSuccess -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val fg = when {
        isWarning -> MaterialTheme.colorScheme.onErrorContainer
        isSuccess -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = when {
                    isWarning -> Icons.Filled.Warning
                    isSuccess -> Icons.Filled.Shield
                    else -> Icons.Filled.Shield
                },
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ToolCallTraceAccordion(
    traces: List<ToolCallTrace>,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (traces.isEmpty()) return
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val blockedCount = traces.count { it.status != "OK" }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Build,
                    contentDescription = null,
                    tint = if (blockedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${traces.size} MCP tool call${if (traces.size == 1) "" else "s"}" +
                        if (blockedCount > 0) " · $blockedCount blocked by guardrail" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse tool trace" else "Expand tool trace",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                    traces.forEachIndexed { idx, trace ->
                        if (idx > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = trace.toolName,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${trace.errorCode ?: trace.status} · ${trace.latencyMs}ms",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (trace.status == "OK") CardamomSecondary else MaterialTheme.colorScheme.error,
                            )
                        }
                        if (trace.argsSummary.isNotBlank() && trace.argsSummary != "{}") {
                            Text(
                                text = "args: ${trace.argsSummary}",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (trace.outputPreview.isNotBlank()) {
                            Text(
                                text = trace.outputPreview.take(180),
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmationPreviewCard(
    confirmation: ConfirmationDoc,
    onConfirm: () -> Unit,
    onSecondConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    paymentSummary: String = "Cash on Delivery",
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(confirmation.id) {
        while (confirmation.confirmationStatus == ConfirmationStatus.PENDING && nowMs <= confirmation.expiresAtMs) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val remainingSec = ((confirmation.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L)
    val isExpired = confirmation.confirmationStatus == ConfirmationStatus.EXPIRED || remainingSec == 0L
    val isUsed = confirmation.confirmationStatus == ConfirmationStatus.USED
    var showHighValueDialog by remember { mutableStateOf(false) }

    if (showHighValueDialog) {
        AlertDialog(
            onDismissRequest = { showHighValueDialog = false },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
            title = { Text("Second Confirmation Required") },
            text = {
                Text(
                    "Your order total of ₹${confirmation.total} exceeds ₹2,000. Please confirm explicitly a second time to authorize placement.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showHighValueDialog = false
                        onSecondConfirm()
                    },
                    modifier = Modifier.testTag("second_confirm_order_button"),
                ) {
                    Text("Confirm ₹${confirmation.total}")
                }
            },
            dismissButton = {
                TextButton(onClick = { showHighValueDialog = false }) { Text("Cancel") }
            },
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.5.dp,
            color = when {
                isUsed -> CardamomSecondary.copy(alpha = 0.5f)
                isExpired -> MaterialTheme.colorScheme.outlineVariant
                confirmation.requiresSecondConfirm -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.primary
            },
        ),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Order Preview · ${confirmation.restaurantName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                SafetyPill(
                    text = when {
                        isUsed -> "USED"
                        isExpired -> "EXPIRED"
                        else -> "${remainingSec / 60}:${"%02d".format(remainingSec % 60)}"
                    },
                    isSuccess = isUsed,
                    isWarning = isExpired,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PriceLine("Subtotal (${confirmation.itemCount} item${if (confirmation.itemCount == 1) "" else "s"})", "₹${confirmation.subtotal}")
                PriceLine("GST (5%)", "₹${confirmation.tax}")
                PriceLine("Delivery Fee", if (confirmation.deliveryFee == 0) "FREE" else "₹${confirmation.deliveryFee}")
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("₹${confirmation.total}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(4.dp))
                    Text("ETA ${confirmation.etaMinutes} min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
                Text(
                    text = "Token: ${confirmation.id}",
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (confirmation.requiresSecondConfirm && !isUsed && !isExpired) {
                SafetyPill(
                    text = "Above ₹2,000 · 2-step confirmation required",
                    isWarning = false,
                )
            }

            if (!isUsed && !isExpired) {
                PriceLine("Payment", paymentSummary)
            }

            if (!isUsed && !isExpired) {
                Button(
                    onClick = {
                        if (confirmation.requiresSecondConfirm && !confirmation.secondConfirmed) {
                            showHighValueDialog = true
                        } else {
                            onConfirm()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_order_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (confirmation.requiresSecondConfirm) "Review & Confirm (Step 1 of 2) · ₹${confirmation.total}"
                        else "Confirm & Place Order · ₹${confirmation.total}",
                    )
                }
            }
        }
    }
}

@Composable
private fun PriceLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrderTimelineCard(
    order: OrderDoc,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onAskHelp: (() -> Unit)? = null,
) {
    val status = order.orderStatus
    var showDetails by remember { mutableStateOf(false) }
    val stages = listOf(
        OrderStatus.PLACED to "Placed",
        OrderStatus.ACCEPTED to "Accepted",
        OrderStatus.PREPARING to "Preparing",
        OrderStatus.OUT_FOR_DELIVERY to "On the way",
        OrderStatus.DELIVERED to "Delivered",
    )
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth().testTag("order_card_${order.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(order.restaurantName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${order.id} · ₹${order.total} · ETA ${order.etaMinutes} min",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SafetyPill(
                    text = status.label,
                    isSuccess = status == OrderStatus.DELIVERED,
                    isWarning = status == OrderStatus.CANCELLED,
                )
            }

            Text(
                text = order.itemsSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (showDetails) 6 else 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (status != OrderStatus.CANCELLED) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    stages.forEachIndexed { idx, (_, shortLabel) ->
                        val active = status.stepIndex >= idx
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .height(5.dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (active) CardamomSecondary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    ),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else if (!order.cancelReason.isNullOrBlank()) {
                Text(
                    text = "Reason: ${order.cancelReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (!status.isCancellable && !status.isTerminal) {
                Text(
                    text = "Kitchen is already working on this order — cancellation is locked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = showDetails) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("order_details_${order.id}"),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Text(
                            text = "Order Details",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        order.items.forEach { item ->
                            val dishName = item["dishName"] as? String ?: "Dish"
                            val qty = (item["quantity"] as? Number)?.toInt() ?: 1
                            val price = (item["price"] as? Number)?.toInt() ?: 0
                            PriceLine("$qty × $dishName", "₹${qty * price}")
                        }
                        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        PriceLine("Subtotal (${order.itemCount} item${if (order.itemCount == 1) "" else "s"})", "₹${order.subtotal}")
                        PriceLine("GST (5%)", "₹${order.tax}")
                        PriceLine("Delivery Fee", if (order.deliveryFee == 0) "FREE" else "₹${order.deliveryFee}")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (order.resolvedPaymentMethod == com.example.model.PaymentMethod.CASH) "Total Due" else "Total Paid",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text("₹${order.total}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        PriceLine("Payment", order.paymentSummary.ifBlank { order.resolvedPaymentMethod.label })
                        HorizontalDivider(Modifier.padding(vertical = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Token: ${order.confirmationId.ifBlank { "Verified" }}",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (order.placedAtMs > 0L) {
                            Text(
                                text = "Placed: ${timeFormatter.format(Date(order.placedAtMs))} · Updated: ${timeFormatter.format(Date(if (order.statusUpdatedAtMs > 0L) order.statusUpdatedAtMs else order.placedAtMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = { showDetails = !showDetails },
                    modifier = Modifier.testTag("toggle_order_details_${order.id}"),
                ) {
                    Icon(
                        imageVector = if (showDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (showDetails) "Hide Details" else "Order Details")
                }
                if (status.isCancellable) {
                    OutlinedButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("cancel_order_button"),
                    ) {
                        Text("Cancel Order")
                    }
                }
                if (onAskHelp != null) {
                    OutlinedButton(
                        onClick = onAskHelp,
                        modifier = Modifier.testTag("ask_help_order_${order.id}"),
                    ) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("AI Support")
                    }
                }
            }
        }
    }
}
