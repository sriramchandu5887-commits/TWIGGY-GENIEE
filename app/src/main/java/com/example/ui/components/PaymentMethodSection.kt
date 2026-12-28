package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PaymentMethod
import com.example.model.PaymentValidator

/**
 * In-memory checkout payment selection state.
 * Raw card number, expiry, and CVV stay strictly in memory and are cleared immediately after order placement.
 */
data class PaymentSelectionState(
    val method: PaymentMethod = PaymentMethod.CASH,
    val upiId: String = "",
    val cardHolderName: String = "",
    val cardNumber: String = "",
    val cardExpiry: String = "",
    val cardCvv: String = "",
) {
    val cardBrand: String
        get() = PaymentValidator.detectCardBrand(cardNumber)

    fun validationError(): String? = when (method) {
        PaymentMethod.CASH -> null
        PaymentMethod.UPI -> when {
            upiId.isBlank() -> "Enter your UPI ID (e.g. name@okaxis)."
            !PaymentValidator.isValidUpiId(upiId) -> "Enter a valid UPI ID like name@okaxis or name@ybl."
            else -> null
        }
        PaymentMethod.DEBIT_CARD, PaymentMethod.CREDIT_CARD -> when {
            cardHolderName.trim().length < 2 -> "Enter the cardholder name."
            !PaymentValidator.isValidCardNumber(cardNumber) -> "Enter a valid card number (13–19 digits)."
            !PaymentValidator.isValidExpiry(cardExpiry) -> "Enter a valid future expiry date (MM/YY)."
            !PaymentValidator.isValidCvv(cardCvv, cardNumber) ->
                if (cardBrand == "Amex") "Enter a 4-digit CVV." else "Enter a 3-digit CVV."
            else -> null
        }
    }

    val isReady: Boolean
        get() = validationError() == null

    fun safeSummary(): String = PaymentValidator.buildSafeSummary(method, upiId, cardNumber)

    fun clearSensitiveFields(): PaymentSelectionState = copy(
        cardHolderName = "",
        cardNumber = "",
        cardExpiry = "",
        cardCvv = "",
    )
}

@Composable
fun PaymentMethodSelectorCard(
    state: PaymentSelectionState,
    onStateChange: ((PaymentSelectionState) -> PaymentSelectionState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val methods = listOf(
        Triple(PaymentMethod.UPI, "UPI ID", Icons.Filled.QrCode2),
        Triple(PaymentMethod.CASH, "Cash (COD)", Icons.Filled.Payments),
        Triple(PaymentMethod.DEBIT_CARD, "Debit Card", Icons.Filled.AccountBalanceWallet),
        Triple(PaymentMethod.CREDIT_CARD, "Credit Card", Icons.Filled.CreditCard),
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("payment_method_selector_card"),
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
                Text(
                    text = "Payment Method",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SafetyPill(
                    text = state.method.shortLabel,
                    isSuccess = state.isReady,
                    isWarning = !state.isReady,
                )
            }

            // 2x2 accessible option tiles
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                methods.chunked(2).forEach { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rowItems.forEach { (method, label, icon) ->
                            PaymentOptionTile(
                                method = method,
                                label = label,
                                icon = icon,
                                selected = state.method == method,
                                onClick = { onStateChange { it.copy(method = method) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Conditional input forms
            AnimatedVisibility(visible = state.method == PaymentMethod.UPI) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = state.upiId,
                        onValueChange = { raw ->
                            val cleaned = raw.trim().take(96)
                            onStateChange { it.copy(upiId = cleaned) }
                        },
                        label = { Text("UPI ID") },
                        placeholder = { Text("yourname@okaxis") },
                        leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null) },
                        isError = state.upiId.isNotBlank() && !PaymentValidator.isValidUpiId(state.upiId),
                        supportingText = {
                            if (state.upiId.isNotBlank() && !PaymentValidator.isValidUpiId(state.upiId)) {
                                Text("Format: username@bankhandle (e.g. sriram@okaxis)")
                            } else {
                                Text("Supports Google Pay, PhonePe, Paytm, BHIM & bank UPI")
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upi_id_input"),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        listOf("@okaxis", "@ybl", "@ibl", "@paytm").forEach { suffix ->
                            AssistChip(
                                onClick = {
                                    onStateChange { current ->
                                        val prefix = current.upiId.substringBefore("@").ifBlank { "name" }
                                        current.copy(upiId = "$prefix$suffix")
                                    }
                                },
                                label = { Text(suffix, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = state.method == PaymentMethod.CASH) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Icon(
                            Icons.Filled.Payments,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Pay cash to the delivery partner when your order arrives. Exact change helps speed up handover.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = state.method == PaymentMethod.DEBIT_CARD || state.method == PaymentMethod.CREDIT_CARD) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.cardHolderName,
                        onValueChange = { raw ->
                            onStateChange { it.copy(cardHolderName = raw.take(60)) }
                        },
                        label = { Text("Name on ${state.method.label}") },
                        placeholder = { Text("Sriram Chandu") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_holder_input"),
                    )
                    OutlinedTextField(
                        value = formatCardDisplay(state.cardNumber),
                        onValueChange = { raw ->
                            val digits = PaymentValidator.digitsOnly(raw).take(19)
                            onStateChange { it.copy(cardNumber = digits) }
                        },
                        label = { Text("Card Number") },
                        placeholder = { Text("XXXX XXXX XXXX XXXX") },
                        leadingIcon = { Icon(Icons.Filled.CreditCard, contentDescription = null) },
                        trailingIcon = {
                            if (state.cardNumber.isNotEmpty()) {
                                Text(
                                    text = state.cardBrand,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 10.dp),
                                )
                            }
                        },
                        isError = state.cardNumber.length >= 13 && !PaymentValidator.isValidCardNumber(state.cardNumber),
                        supportingText = {
                            if (state.cardNumber.length >= 13 && !PaymentValidator.isValidCardNumber(state.cardNumber)) {
                                Text("Card number looks invalid — please double-check the digits.")
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_number_input"),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = state.cardExpiry,
                            onValueChange = { raw ->
                                val formatted = formatExpiryInput(raw)
                                onStateChange { it.copy(cardExpiry = formatted) }
                            },
                            label = { Text("Expiry (MM/YY)") },
                            placeholder = { Text("08/29") },
                            isError = state.cardExpiry.length == 5 && !PaymentValidator.isValidExpiry(state.cardExpiry),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("card_expiry_input"),
                        )
                        OutlinedTextField(
                            value = state.cardCvv,
                            onValueChange = { raw ->
                                val maxLen = if (state.cardBrand == "Amex") 4 else 3
                                val digits = PaymentValidator.digitsOnly(raw).take(maxLen)
                                onStateChange { it.copy(cardCvv = digits) }
                            },
                            label = { Text("CVV") },
                            placeholder = { Text(if (state.cardBrand == "Amex") "4 digits" else "3 digits") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("card_cvv_input"),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Demo checkout: full card numbers & CVVs are never stored. Only the masked brand & last 4 digits are saved with your order.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentOptionTile(
    method: PaymentMethod,
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        onClick = onClick,
        modifier = modifier
            .height(52.dp)
            .testTag("payment_option_${method.wireValue.lowercase()}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatCardDisplay(rawDigits: String): String =
    PaymentValidator.digitsOnly(rawDigits).take(19).chunked(4).joinToString(" ")

private fun formatExpiryInput(raw: String): String {
    val digits = PaymentValidator.digitsOnly(raw).take(4)
    return if (digits.length > 2) "${digits.substring(0, 2)}/${digits.substring(2)}" else digits
}
