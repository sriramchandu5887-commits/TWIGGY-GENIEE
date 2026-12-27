package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DishEntity
import com.example.data.local.RestaurantEntity
import com.example.mcp.TwiggyMcpTools
import com.example.model.CityRegistry
import com.example.model.DietGuard
import com.example.model.DietType
import com.example.model.EtaCalculator
import com.example.model.UserProfile
import com.example.ui.ExploreFilters
import com.example.ui.RestaurantExploreItem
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
    onUpdateFilters: ((ExploreFilters) -> ExploreFilters) -> Unit,
    onOpenMenu: (RestaurantEntity) -> Unit,
    onCloseMenu: () -> Unit,
    onAddDish: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowMin = TwiggyMcpTools.currentLocalMinuteOfDay()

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
                isOpen = selectedRestaurant.isOpen && EtaCalculator.isRestaurantOpen(selectedRestaurant.openTime, selectedRestaurant.closeTime, nowMin),
                onAddDish = onAddDish,
                onClose = onCloseMenu,
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "Explore ${filters.selectedCity ?: "All Cities"}",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "${filteredRestaurants.size} of $totalRestaurants restaurants · $totalDishes dishes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                items(filteredRestaurants, key = { it.restaurant.id }) { item ->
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
}

@Composable
private fun RestaurantCard(
    restaurant: RestaurantEntity,
    safeCount: Int,
    totalCount: Int,
    isOpen: Boolean,
    onClick: () -> Unit,
) {
    val imageRes = if (restaurant.imageKey == "asian") R.drawable.img_cuisine_asian else R.drawable.img_cuisine_indian
    val previewPainter = if (LocalInspectionMode.current) painterResource(imageRes) else null

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    model = imageRes,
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${restaurant.cuisine} · ${restaurant.city}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text("·", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = "Restaurant timings",
                        tint = if (isOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "${restaurant.openHoursLabel} · ${if (isOpen) "Open" else "Closed"}",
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

@Composable
private fun MenuSheetContent(
    restaurant: RestaurantEntity,
    dishes: List<DishEntity>,
    profile: UserProfile,
    isOpen: Boolean,
    onAddDish: (String) -> Unit,
    onClose: () -> Unit,
) {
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

        if (restaurant.hasInjectionPayload) {
            Spacer(Modifier.height(6.dp))
            SafetyPill(
                text = "Catalog contains prompt-injection text — stored strictly as untrusted data",
                isWarning = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(dishes, key = { it.id }) { dish ->
                val dishDiet = DietType.fromWire(dish.diet)
                val dietOk = DietGuard.isCompatible(profile.dietType, dishDiet)
                val allergenConflicts = DietGuard.allergenConflicts(profile.allergens, dish.allergens)
                val eta = EtaCalculator.estimateMinutes(dish.prepTimeMinutes, profile.latitude, profile.longitude, restaurant.latitude, restaurant.longitude)
                val blockedReason = when {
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
                        if (blockedReason != null) {
                            OutlinedButton(
                                onClick = { onAddDish(dish.id) }, // Still triggers MCP guard to demonstrate code-level block!
                                modifier = Modifier.testTag("test_guard_dish_${dish.id}"),
                            ) {
                                Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Test")
                            }
                        } else {
                            Button(
                                onClick = { onAddDish(dish.id) },
                                modifier = Modifier.testTag("add_dish_${dish.id}"),
                            ) {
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
