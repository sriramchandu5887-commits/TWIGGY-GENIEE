package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CartItemDoc
import com.example.model.ChatMessageDoc
import com.example.model.ConfirmationDoc
import com.example.model.OrderDoc
import com.example.model.UserProfile
import com.example.ui.GenieLiveState
import com.example.ui.components.ConfirmationPreviewCard
import com.example.ui.components.DietBadge
import com.example.ui.components.OrderTimelineCard
import com.example.ui.components.SafetyPill
import com.example.ui.components.ToolCallTraceAccordion

@Composable
fun GenieChatScreen(
    profile: UserProfile,
    messages: List<ChatMessageDoc>,
    genieState: GenieLiveState,
    cartItems: List<CartItemDoc>,
    confirmations: List<ConfirmationDoc>,
    orders: List<OrderDoc>,
    onSend: (String) -> Unit,
    onClearChat: () -> Unit,
    onConfirmOrder: (String) -> Unit,
    onSecondConfirmOrder: (String) -> Unit,
    onCancelOrder: (String) -> Unit,
    onOpenCartTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val confirmationsById = remember(confirmations) { confirmations.associateBy { it.id } }
    val ordersById = remember(orders) { orders.associateBy { it.id } }

    LaunchedEffect(messages.size, genieState.streamingText, genieState.activeTraces.size) {
        val totalItems = messages.size + if (genieState.isSending) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Slim Header bar showing active guardrails
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Twiggy Genie",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "AI Order & Customer Support Assistant",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DietBadge(profile.dietType)
                        Text(
                            text = "· ${profile.city} · ≤ ₹${profile.defaultBudget}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (profile.allergens.isNotEmpty()) {
                            Text(
                                text = "· No ${profile.allergens.joinToString("/")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier.testTag("clear_chat_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Clear conversation",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Chat Feed
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty() && !genieState.isSending) {
                GenieEmptyWelcome(
                    profile = profile,
                    onPickPrompt = { prompt ->
                        onSend(prompt)
                    },
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(messages, key = { it.id.ifBlank { "${it.timestampMs}_${it.role}" } }) { msg ->
                        when (msg.role) {
                            "user" -> UserBubble(msg.text)
                            "system_event" -> LiveEventBanner(msg.text, ordersById[msg.orderId], onCancelOrder, onSend)
                            else -> AssistantBubble(
                                text = msg.text,
                                traces = msg.parsedToolCalls,
                                safetyFlag = msg.safetyFlag,
                                preview = msg.previewConfirmationId?.let { confirmationsById[it] },
                                order = msg.orderId?.let { ordersById[it] },
                                onConfirmOrder = onConfirmOrder,
                                onSecondConfirmOrder = onSecondConfirmOrder,
                                onCancelOrder = onCancelOrder,
                                onAskHelp = { ord ->
                                    onSend("Help me with order ${ord.id} from ${ord.restaurantName} (status: ${ord.orderStatus.label})")
                                },
                            )
                        }
                    }

                    if (genieState.isSending) {
                        item(key = "streaming_assistant") {
                            AssistantBubble(
                                text = genieState.streamingText.ifBlank { "Checking safe menus & guardrails..." },
                                traces = genieState.activeTraces,
                                safetyFlag = null,
                                preview = null,
                                order = null,
                                isStreaming = true,
                                onConfirmOrder = {},
                                onSecondConfirmOrder = {},
                                onCancelOrder = {},
                            )
                        }
                    }
                }
            }
        }

        // Persistent Mini Cart Bar when cart has items
        if (cartItems.isNotEmpty()) {
            val totalQty = cartItems.sumOf { it.quantity }
            val subtotal = cartItems.sumOf { it.price * it.quantity }
            Surface(
                color = MaterialTheme.colorScheme.secondary,
                shape = RoundedCornerShape(16.dp),
                onClick = onOpenCartTab,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("mini_cart_bar"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "$totalQty item${if (totalQty == 1) "" else "s"} · ${cartItems.first().restaurantName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "₹$subtotal · View Cart →",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondary,
                    )
                }
            }
        }

        // Quick prompt suggestions strip (Order Services + Customer Service)
        if (messages.isNotEmpty()) {
            val followUps = listOf(
                "Track my order",
                "Cancel order",
                "Help & refunds",
                "Delivery policy",
                "Preview my order",
                "Make it two",
                "Something less spicy",
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                followUps.forEach { suggestion ->
                    AssistChip(
                        onClick = { if (!genieState.isSending) onSend(suggestion) },
                        label = { Text(suggestion, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }

        // Rounded Pill Chat Composer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Ask Genie for spicy veg under ₹300…") },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank() && !genieState.isSending) {
                            onSend(inputText)
                            inputText = ""
                        }
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field"),
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                color = if (inputText.isNotBlank() && !genieState.isSending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CircleShape,
                onClick = {
                    if (inputText.isNotBlank() && !genieState.isSending) {
                        onSend(inputText)
                        inputText = ""
                    }
                },
                modifier = Modifier
                    .size(50.dp)
                    .testTag("send_chat_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (genieState.isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message",
                            tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenieEmptyWelcome(
    profile: UserProfile,
    onPickPrompt: (String) -> Unit,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_genie_welcome) else null
    val starterPrompts = buildList {
        add("Order something spicy under ₹300 that arrives in 30 minutes, no peanuts, I'm vegetarian.")
        add("Track my latest order and tell me if I can cancel it.")
        add("What is your cancellation, refund, and delivery fee policy?")
        add("I have an issue with a late delivery or wrong item — open a support ticket.")
        if (profile.preferredRestaurants.isNotEmpty()) {
            add("Order my usual from ${profile.preferredRestaurants.first()}?")
        }
        add("Show me safe dishes in ${profile.city} matching my profile.")
    }

    LazyColumn(
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            AsyncImage(
                model = R.drawable.img_genie_welcome,
                contentDescription = "Twiggy Genie magic lamp illustration",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .aspectRatio(4f / 3f),
            )
        }
        item {
            Text(
                text = "What are you craving tonight?",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Order safely or get 24×7 customer support for tracking, cancellations, refunds, and policies across all 120 restaurants & 3,000 dishes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        items(starterPrompts) { prompt ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = { onPickPrompt(prompt) },
                modifier = Modifier.fillMaxWidth().widthIn(max = 540.dp),
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AssistantBubble(
    text: String,
    traces: List<com.example.model.ToolCallTrace>,
    safetyFlag: String?,
    preview: ConfirmationDoc?,
    order: OrderDoc?,
    isStreaming: Boolean = false,
    onConfirmOrder: (String) -> Unit,
    onSecondConfirmOrder: (String) -> Unit,
    onCancelOrder: (String) -> Unit,
    onAskHelp: (OrderDoc) -> Unit = {},
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (safetyFlag != null) {
                    SafetyPill(
                        text = safetyFlag,
                        isWarning = safetyFlag.contains("blocked", true) || safetyFlag.contains("injection", true),
                        isSuccess = !safetyFlag.contains("blocked", true) && !safetyFlag.contains("ERROR", true),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (isStreaming) {
                        Spacer(Modifier.width(8.dp))
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    }
                }
            }
        }

        if (traces.isNotEmpty()) {
            ToolCallTraceAccordion(traces = traces)
        }
        if (preview != null) {
            ConfirmationPreviewCard(
                confirmation = preview,
                onConfirm = { onConfirmOrder(preview.id) },
                onSecondConfirm = { onSecondConfirmOrder(preview.id) },
            )
        }
        if (order != null) {
            OrderTimelineCard(
                order = order,
                onCancel = { onCancelOrder(order.id) },
                onAskHelp = { onAskHelp(order) },
            )
        }
    }
}

@Composable
private fun LiveEventBanner(
    text: String,
    order: OrderDoc?,
    onCancelOrder: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
        if (order != null && order.orderStatus.isCancellable) {
            OrderTimelineCard(
                order = order,
                onCancel = { onCancelOrder(order.id) },
                onAskHelp = { onSendPrompt("Help me with order ${order.id} from ${order.restaurantName}") },
            )
        }
    }
}
