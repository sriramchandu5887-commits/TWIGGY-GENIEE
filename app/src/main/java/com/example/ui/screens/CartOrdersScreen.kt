package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CartHasher
import com.example.model.CartItemDoc
import com.example.model.CartLineSnapshot
import com.example.model.ConfirmationDoc
import com.example.model.ConfirmationStatus
import com.example.model.DietType
import com.example.model.OrderDoc
import com.example.ui.components.ConfirmationPreviewCard
import com.example.ui.components.DietBadge
import com.example.ui.components.OrderTimelineCard
import com.example.ui.components.PaymentMethodSelectorCard
import com.example.ui.components.PaymentSelectionState

@Composable
fun CartOrdersScreen(
    uid: String,
    cartItems: List<CartItemDoc>,
    confirmations: List<ConfirmationDoc>,
    orders: List<OrderDoc>,
    paymentState: PaymentSelectionState,
    simulationSpeed: Int,
    selectedSection: Int,
    onSelectSection: (Int) -> Unit,
    onUpdateQuantity: (String, Int) -> Unit,
    onUpdatePaymentState: ((PaymentSelectionState) -> PaymentSelectionState) -> Unit,
    onClearCart: () -> Unit,
    onPreviewOrder: () -> Unit,
    onConfirmOrder: (String) -> Unit,
    onSecondConfirmOrder: (String) -> Unit,
    onCancelOrder: (String) -> Unit,
    onChangeSimSpeed: (Int) -> Unit,
    onAskHelp: (String) -> Unit,
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCartHash = remember(uid, cartItems) {
        if (cartItems.isEmpty()) null
        else {
            val restId = cartItems.first().restaurantId
            val snapshots = cartItems.map { CartLineSnapshot(it.dishId, it.dishName, it.quantity, it.price) }
            CartHasher.hash(uid, restId, snapshots)
        }
    }
    val latestPendingConfirmation = confirmations.firstOrNull {
        it.confirmationStatus == ConfirmationStatus.PENDING && !it.isExpired()
    }
    val activeConfirmation = latestPendingConfirmation?.takeIf {
        currentCartHash != null && it.cartHash == currentCartHash
    }
    val hasStalePreview = latestPendingConfirmation != null && currentCartHash != null && activeConfirmation == null

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Cart & Orders", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedSection == 0,
                    onClick = { onSelectSection(0) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) {
                    Text("Cart (${cartItems.sumOf { it.quantity }})")
                }
                SegmentedButton(
                    selected = selectedSection == 1,
                    onClick = { onSelectSection(1) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) {
                    Text("Orders (${orders.size})")
                }
            }
        }

        if (selectedSection == 0) {
            if (cartItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = CircleShape,
                            modifier = Modifier.size(88.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.ShoppingBag,
                                    contentDescription = null,
                                    modifier = Modifier.size(42.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Text("Your cart is empty", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Ask Genie or browse Explore to add safe dishes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onExplore,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("empty_cart_explore_button"),
                        ) {
                            Text("Browse Restaurants")
                        }
                    }
                }
            } else {
                val itemCount = cartItems.sumOf { it.quantity }
                val subtotal = cartItems.sumOf { it.price * it.quantity }
                val freeDeliveryThreshold = 799
                val remainingForFree = (freeDeliveryThreshold - subtotal).coerceAtLeast(0)
                val deliveryProgress = (subtotal.toFloat() / freeDeliveryThreshold.toFloat()).coerceIn(0f, 1f)

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "cart_summary_header", contentType = "cart_summary") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cartItems.first().restaurantName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$itemCount item${if (itemCount == 1) "" else "s"} · Subtotal ₹$subtotal",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = onClearCart) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear")
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocalShipping,
                                        contentDescription = null,
                                        tint = if (remainingForFree == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (remainingForFree == 0) "FREE delivery unlocked!" else "Add ₹$remainingForFree more for FREE delivery",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (remainingForFree == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { deliveryProgress },
                                    color = if (remainingForFree == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                )
                            }
                        }
                    }

                    items(
                        items = cartItems,
                        key = { it.dishId },
                        contentType = { "cart_item" },
                    ) { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        DietBadge(DietType.fromWire(item.diet), showLabel = false)
                                        Text(item.dishName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(
                                        text = "₹${item.price} each · ETA ${item.etaMinutes} min",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onUpdateQuantity(item.dishId, item.quantity - 1) },
                                        modifier = Modifier.testTag("qty_minus_${item.dishId}"),
                                    ) {
                                        Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity")
                                    }
                                    Text(
                                        text = "${item.quantity}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    IconButton(
                                        enabled = item.quantity < 25,
                                        onClick = { onUpdateQuantity(item.dishId, item.quantity + 1) },
                                        modifier = Modifier.testTag("qty_plus_${item.dishId}"),
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "Increase quantity")
                                    }
                                }
                            }
                        }
                    }

                    item(key = "payment_selector", contentType = "payment_selector") {
                        PaymentMethodSelectorCard(
                            state = paymentState,
                            onStateChange = onUpdatePaymentState,
                        )
                    }

                    if (hasStalePreview) {
                        item(key = "stale_preview_notice", contentType = "notice") {
                            Text(
                                text = "Your cart changed since the last preview. Tap Preview Order below to refresh your total.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }

                    item(key = "preview_order_cta", contentType = "cta") {
                        Button(
                            onClick = onPreviewOrder,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("preview_order_button"),
                        ) {
                            Text("Preview Order & Generate Confirmation Token")
                        }
                    }

                    if (activeConfirmation != null) {
                        item(key = "active_confirmation_${activeConfirmation.id}", contentType = "confirmation") {
                            ConfirmationPreviewCard(
                                confirmation = activeConfirmation,
                                paymentSummary = paymentState.safeSummary(),
                                onConfirm = { onConfirmOrder(activeConfirmation.id) },
                                onSecondConfirm = { onSecondConfirmOrder(activeConfirmation.id) },
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        onClick = { onAskHelp("I need customer support with my orders or a policy question.") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("orders_ai_support_card"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SupportAgent,
                                contentDescription = "AI Customer Support",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "AI Customer Support & Order Help",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "Track, cancel, check refund policies, or raise a support ticket.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Order Simulator Speed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            listOf(1, 5, 10, 20).forEach { speed ->
                                FilterChip(
                                    selected = simulationSpeed == speed,
                                    onClick = { onChangeSimSpeed(speed) },
                                    label = { Text("${speed}x") },
                                )
                            }
                        }
                    }
                }

                if (orders.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "No orders yet. Preview & confirm your cart to see live lifecycle tracking!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(
                        items = orders,
                        key = { it.id },
                        contentType = { "order_card" },
                    ) { order ->
                        OrderTimelineCard(
                            order = order,
                            onCancel = { onCancelOrder(order.id) },
                            onAskHelp = {
                                onAskHelp("Help me with order ${order.id} from ${order.restaurantName} (status: ${order.orderStatus.label})")
                            },
                        )
                    }
                }
            }
        }
    }
}
