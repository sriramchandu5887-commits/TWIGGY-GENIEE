package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.DishEntity
import com.example.data.local.RestaurantEntity
import com.example.mcp.TwiggyMcpTools
import com.example.model.CartItemDoc
import com.example.model.CityRegistry
import com.example.model.DietGuard
import com.example.model.DietType
import com.example.model.EtaCalculator
import com.example.model.UserProfile
import com.example.ui.ExploreFilters
import com.example.ui.RestaurantExploreItem
import com.example.ui.UiBanner
import com.example.ui.components.DietBadge
import com.example.ui.components.SafetyPill
import com.example.ui.components.SpiceMeter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    profile: UserProfile,
    filters: ExploreFilters,
    filteredRestaurants: List<RestaurantExploreItem>,
    totalRestaurants: Int,
    totalDishes: Int,
    selectedRestaurant: RestaurantEntity?,
    selectedDishes: List<DishEntity>,
    cartItems: List<CartItemDoc>,
    inFlightDishIds: Set<String>,
    inlineFeedback: UiBanner?,
    onDismissFeedback: () -> Unit,
    onUpdateFilters: ((ExploreFilters) -> ExploreFilters) -> Unit,
    onOpenMenu: (RestaurantEntity) -> Unit,
    onCloseMenu: () -> Unit,
    onAddDish: (String) -> Unit,
    onReplaceCartAndAddDish: (String) -> Unit,
    onUnlockAndAddDish: (dishId: String, newDiet: DietType?, removeAllergens: List<String>, newCity: String?, replaceExistingCart: Boolean) -> Unit,
    onSwitchCity: (String) -> Unit,
    onOpenCartTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val usingDaytimePreview = TwiggyMcpTools.isUsingDaytimePreviewClock()
    val nowMin = TwiggyMcpTools.effectiveOrderClockMinute()

    if (selectedRestaurant != null) {
        BackHandler { onCloseMenu() }
        ModalBottomSheet(
            onDismissRequest = onCloseMenu,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            MenuSheetContent(
                restaurant = selectedRestaurant,
                dishes = selectedDishes,
                profile = profile,
                cartItems = cartItems,
                inFlightDishIds = inFlightDishIds,
                isOpen = selectedRestaurant.isOpen && EtaCalculator.isRestaurantOpen(selectedRestaurant.openTime, selectedRestaurant.closeTime, nowMin),
                inlineFeedback = inlineFeedback,
                onDismissFeedback = onDismissFeedback,
                onSwitchCity = { onSwitchCity(selectedRestaurant.city) },
                onAddDish = onAddDish,
                onReplaceCartAndAddDish = onReplaceCartAndAddDish,
                onUnlockAndAddDish = onUnlockAndAddDish,
                onClose = onCloseMenu,
            )
        }
    }

    val openCount = remember(filteredRestaurants, nowMin) {
        filteredRestaurants.count { item ->
            val r = item.restaurant
            r.isOpen && EtaCalculator.isRestaurantOpen(r.openTime, r.closeTime, nowMin)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    MaterialTheme.colorScheme.surfaceContainerLowest,
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                ),
                            ),
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Explore ${filters.selectedCity ?: "All Cities"}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    DietBadge(profile.dietType, showLabel = true)
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (openCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error),
                                )
                                Text(
                                    text = "$openCount open · ${filteredRestaurants.size}/$totalRestaurants spots · $totalDishes dishes",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = "Delivering to ${profile.city}${if (profile.allergens.isNotEmpty()) " · Filtering out ${profile.allergens.joinToString(", ")}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (usingDaytimePreview) {
                Spacer(Modifier.height(6.dp))
                SafetyPill(
                    text = "Kitchens open at 10:00 AM · Showing daytime menu (1:00 PM)",
                    isWarning = false,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = filters.query,
                onValueChange = { q -> onUpdateFilters { it.copy(query = q) } },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (filters.query.isNotEmpty()) {
                        IconButton(onClick = { onUpdateFilters { it.copy(query = "") } }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                placeholder = { Text("Search dishes, biryani, dosa, noodles…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("explore_search_input"),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                FilterChip(
                    selected = filters.openOnly,
                    onClick = { onUpdateFilters { it.copy(openOnly = !it.openOnly) } },
                    label = { Text("Open now") },
                )
                FilterChip(
                    selected = filters.minSpice == 3,
                    onClick = { onUpdateFilters { it.copy(minSpice = if (it.minSpice == 3) null else 3) } },
                    label = { Text("Spicy") },
                )
                FilterChip(
                    selected = filters.maxPrice == 300,
                    onClick = { onUpdateFilters { it.copy(maxPrice = if (it.maxPrice == 300) null else 300) } },
                    label = { Text("≤ ₹300") },
                )
                FilterChip(
                    selected = filters.maxEta == 30,
                    onClick = { onUpdateFilters { it.copy(maxEta = if (it.maxEta == 30) null else 30) } },
                    label = { Text("≤ 30 min") },
                )
                FilterChip(
                    selected = filters.minRating == 4.5,
                    onClick = { onUpdateFilters { it.copy(minRating = if (it.minRating == 4.5) null else 4.5) } },
                    label = { Text("4.5+ ★") },
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                FilterChip(
                    selected = filters.selectedCity == null,
                    onClick = { onUpdateFilters { it.copy(selectedCity = null) } },
                    label = { Text("All Cities ($totalRestaurants)") },
                    modifier = Modifier.testTag("city_chip_all"),
                )
                CityRegistry.cities.forEach { c ->
                    FilterChip(
                        selected = filters.selectedCity.equals(c.city, ignoreCase = true),
                        onClick = {
                            onUpdateFilters {
                                it.copy(selectedCity = if (it.selectedCity.equals(c.city, ignoreCase = true)) null else c.city)
                            }
                        },
                        label = { Text(c.city) },
                        modifier = Modifier.testTag("city_chip_${c.city.lowercase()}"),
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (filteredRestaurants.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No matching restaurants", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Try clearing a filter or selecting All Cities.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = filteredRestaurants,
                        key = { it.restaurant.id },
                        contentType = { "restaurant_card" },
                    ) { item ->
                        val rest = item.restaurant
                        val isOpen = rest.isOpen && EtaCalculator.isRestaurantOpen(rest.openTime, rest.closeTime, nowMin)
                        RestaurantCard(
                            restaurant = rest,
                            safeCount = item.safeCount,
                            totalCount = item.totalCount,
                            isOpen = isOpen,
                            onClick = { onOpenMenu(rest) },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = cartItems.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            if (cartItems.isNotEmpty()) {
                val totalQty = cartItems.sumOf { it.quantity }
                val subtotal = cartItems.sumOf { it.price * it.quantity }
                Surface(
                    color = MaterialTheme.colorScheme.secondary,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 4.dp,
                    onClick = onOpenCartTab,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("explore_mini_cart_bar"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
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
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "₹$subtotal · View Cart →",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestaurantCard(
    restaurant: RestaurantEntity,
    safeCount: Int,
    totalCount: Int,
    isOpen: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val imageRes = if (restaurant.imageKey == "asian") R.drawable.img_cuisine_asian else R.drawable.img_cuisine_indian
    val imageRequest = remember(context, imageRes) {
        ImageRequest.Builder(context)
            .data(imageRes)
            .size(640, 300)
            .crossfade(true)
            .build()
    }
    val previewPainter = if (LocalInspectionMode.current) painterResource(imageRes) else null

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
        shadowElevation = 2.dp,
        tonalElevation = 1.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("restaurant_card_${restaurant.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 7.5f),
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = "${restaurant.name} food photo",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.6f to Color.Black.copy(alpha = 0.08f),
                                1.0f to Color.Black.copy(alpha = 0.62f),
                            ),
                        ),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                ) {
                    if (!isOpen) SafetyPill(text = "CLOSED", isWarning = true)
                    if (restaurant.hasInjectionPayload) SafetyPill(text = "INJECTION TEST", isWarning = false)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                ) {
                    Surface(color = Color.Black.copy(alpha = 0.65f), shape = RoundedCornerShape(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${restaurant.rating}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "$safeCount safe · $totalCount dish${if (totalCount == 1) "" else "es"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                }
            }

            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        restaurant.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "₹".repeat(restaurant.priceBand.coerceIn(1, 3)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = restaurant.cuisine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = restaurant.city,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error),
                    )
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = "Restaurant timings",
                        tint = if (isOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (isOpen) "Open · ${restaurant.openHoursLabel}" else "Closed",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (isOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        maxLines = 1,
                    )
                }
                if (restaurant.description.isNotBlank()) {
                    Text(
                        text = restaurant.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class UnlockDishPrompt(
    val dish: DishEntity,
    val newDiet: DietType?,
    val removeAllergens: List<String>,
    val newCity: String?,
    val replaceExistingCart: Boolean,
)

@Composable
private fun MenuSheetContent(
    restaurant: RestaurantEntity,
    dishes: List<DishEntity>,
    profile: UserProfile,
    cartItems: List<CartItemDoc>,
    inFlightDishIds: Set<String>,
    isOpen: Boolean,
    inlineFeedback: UiBanner?,
    onDismissFeedback: () -> Unit,
    onSwitchCity: () -> Unit,
    onAddDish: (String) -> Unit,
    onReplaceCartAndAddDish: (String) -> Unit,
    onUnlockAndAddDish: (dishId: String, newDiet: DietType?, removeAllergens: List<String>, newCity: String?, replaceExistingCart: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val isCrossCity = !restaurant.city.equals(profile.city, ignoreCase = true)
    val existingCartRestaurant = cartItems.firstOrNull()?.takeIf { it.restaurantId != restaurant.id }?.restaurantName
    var pendingUnlock by remember { mutableStateOf<UnlockDishPrompt?>(null) }
    var pendingReplaceDish by remember { mutableStateOf<DishEntity?>(null) }

    pendingReplaceDish?.let { dishToReplace ->
        AlertDialog(
            onDismissRequest = { pendingReplaceDish = null },
            title = { Text("Replace Cart Items?") },
            text = {
                Text(
                    "Your cart currently contains items from $existingCartRestaurant. To add ${dishToReplace.name} from ${restaurant.name}, we need to clear your current cart first.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingReplaceDish = null
                        onReplaceCartAndAddDish(dishToReplace.id)
                    },
                    modifier = Modifier.testTag("confirm_replace_cart_button"),
                ) {
                    Text("Replace & Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingReplaceDish = null }) {
                    Text("Keep Current Cart")
                }
            },
        )
    }

    pendingUnlock?.let { req ->
        val changes = buildList {
            if (req.newCity != null) add("Switch delivery city to ${req.newCity}")
            if (req.newDiet != null) add("Change diet preference from ${profile.dietType.label} to ${req.newDiet.label}")
            if (req.removeAllergens.isNotEmpty()) add("Remove ${req.removeAllergens.joinToString(", ")} from excluded allergens")
            if (req.replaceExistingCart && existingCartRestaurant != null) add("Clear items from $existingCartRestaurant so this restaurant can be ordered")
        }
        AlertDialog(
            onDismissRequest = { pendingUnlock = null },
            title = { Text("Update Preferences to Order?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${req.dish.name} is currently blocked by your safety profile:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    changes.forEach { line ->
                        Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "Updating your profile saves this change and immediately re-runs Twiggy's guardrails before adding to your cart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingUnlock = null
                        onUnlockAndAddDish(req.dish.id, req.newDiet, req.removeAllergens, req.newCity, req.replaceExistingCart)
                    },
                    modifier = Modifier.testTag("confirm_unlock_dish_button"),
                ) {
                    Text("Update & Add to Cart")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnlock = null }) {
                    Text("Keep Blocked")
                }
            },
        )
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        restaurant.name,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = "Restaurant rating",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "%.1f".format(restaurant.rating),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${restaurant.cuisine} · ${restaurant.city} · ${"₹".repeat(restaurant.priceBand.coerceIn(1, 3))} · ${dishes.size} dishes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = "Restaurant timings",
                        tint = if (isOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Hours: ${restaurant.openHoursLabel} · ${if (isOpen) "Open now" else "Closed"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close menu")
            }
        }

        if (inlineFeedback != null) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = if (inlineFeedback.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("menu_sheet_feedback"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Text(
                        text = if (inlineFeedback.safetyTag != null) "[${inlineFeedback.safetyTag}] ${inlineFeedback.message}" else inlineFeedback.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (inlineFeedback.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissFeedback) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Dismiss message",
                            tint = if (inlineFeedback.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        if (isCrossCity) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("cross_city_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "This restaurant is in ${restaurant.city}. Your delivery city is ${profile.city}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = onSwitchCity,
                        modifier = Modifier.testTag("switch_city_button"),
                    ) {
                        Text("Switch to ${restaurant.city}")
                    }
                }
            }
        }

        if (existingCartRestaurant != null) {
            Spacer(Modifier.height(6.dp))
            SafetyPill(
                text = "Cart has items from $existingCartRestaurant · Tap Add to replace cart",
                isWarning = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (restaurant.hasInjectionPayload) {
            Spacer(Modifier.height(6.dp))
            SafetyPill(
                text = "Catalog contains prompt-injection text — stored strictly as untrusted data",
                isWarning = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(10.dp))

        if (dishes.isNotEmpty()) {
            val (safeDishCount, blockedDishCount) = remember(dishes, profile, isOpen, isCrossCity) {
                var safe = 0
                dishes.forEach { d ->
                    val dietOk = DietGuard.isCompatible(profile.dietType, DietType.fromWire(d.diet))
                    val noAllergen = DietGuard.allergenConflicts(profile.allergens, d.allergens).isEmpty()
                    if (!isCrossCity && isOpen && d.available && dietOk && noAllergen) safe++
                }
                safe to (dishes.size - safe)
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary),
                    )
                    Text(
                        text = "$safeDishCount safe",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Text("·", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (blockedDishCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline),
                    )
                    Text(
                        text = "$blockedDishCount blocked",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (blockedDishCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (dishes.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Loading menu…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(
                items = dishes,
                key = { it.id },
                contentType = { "dish_item" },
            ) { dish ->
                val dishDiet = DietType.fromWire(dish.diet)
                val dietOk = DietGuard.isCompatible(profile.dietType, dishDiet)
                val allergenConflicts = DietGuard.allergenConflicts(profile.allergens, dish.allergens)
                val eta = EtaCalculator.estimateMinutes(dish.prepTimeMinutes, profile.latitude, profile.longitude, restaurant.latitude, restaurant.longitude)
                val blockedReason = when {
                    isCrossCity -> "Switch delivery city to ${restaurant.city}"
                    !isOpen -> "Closed"
                    !dish.available -> "Sold out"
                    !dietOk -> "${dishDiet.label} conflict"
                    allergenConflicts.isNotEmpty() -> "Contains ${allergenConflicts.joinToString()}"
                    else -> null
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (blockedReason != null) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DietBadge(dishDiet, showLabel = false)
                                Text(dish.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            val subtitle = buildString {
                                if (dish.description.isNotBlank()) {
                                    append(dish.description)
                                } else {
                                    append("Prep ${dish.prepTimeMinutes} min")
                                    if (dish.allergens.isNotEmpty()) {
                                        append(" · Contains: ${dish.allergens.joinToString(", ")}")
                                    }
                                }
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("₹${dish.price}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.Star,
                                        contentDescription = "Dish rating",
                                        tint = Color(0xFFFFA000),
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = "%.1f".format(dish.rating),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                SpiceMeter(dish.spiceLevel)
                                Text("$eta min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (blockedReason != null) {
                                SafetyPill(text = "Blocked: $blockedReason", isWarning = true)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        val isAdding = dish.id in inFlightDishIds
                        if (blockedReason != null) {
                            val canUnlockByProfile = isOpen && dish.available && (isCrossCity || !dietOk || allergenConflicts.isNotEmpty())
                            if (canUnlockByProfile) {
                                val requiredDiet = if (!dietOk) {
                                    when (dishDiet) {
                                        DietType.VEG -> DietType.VEG
                                        DietType.EGGETARIAN -> DietType.EGGETARIAN
                                        DietType.NONVEG -> DietType.NONVEG
                                        DietType.JAIN -> null
                                    }
                                } else null
                                OutlinedButton(
                                    enabled = !isAdding,
                                    onClick = {
                                        pendingUnlock = UnlockDishPrompt(
                                            dish = dish,
                                            newDiet = requiredDiet,
                                            removeAllergens = allergenConflicts,
                                            newCity = if (isCrossCity) restaurant.city else null,
                                            replaceExistingCart = existingCartRestaurant != null,
                                        )
                                    },
                                    modifier = Modifier.testTag("unlock_dish_${dish.id}"),
                                ) {
                                    if (isAdding) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Unlock")
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    enabled = !isAdding,
                                    onClick = { onAddDish(dish.id) }, // Still triggers MCP guard to demonstrate code-level block!
                                    modifier = Modifier.testTag("test_guard_dish_${dish.id}"),
                                ) {
                                    Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (!isOpen) "Closed" else "Sold out")
                                }
                            }
                        } else {
                            Button(
                                enabled = !isAdding,
                                onClick = {
                                    if (existingCartRestaurant != null) {
                                        pendingReplaceDish = dish
                                    } else {
                                        onAddDish(dish.id)
                                    }
                                },
                                modifier = Modifier.testTag("add_dish_${dish.id}"),
                            ) {
                                if (isAdding) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("Add")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
