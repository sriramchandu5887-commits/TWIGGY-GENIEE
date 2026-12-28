package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.ui.TwiggyViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CartOrdersScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.GenieChatScreen
import com.example.ui.screens.ProfileEvalsScreen
import com.example.ui.theme.TwiggyGenieTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check init with launch intent BEFORE Compose / ViewModels / Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Edge-to-edge display
        enableEdgeToEdge()

        setContent {
            TwiggyGenieTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    TwiggyRootApp()
                }
            }
        }
    }
}

private data class NavTab(
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
)

private val APP_TABS = listOf(
    NavTab("Genie", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab("Explore", Icons.Filled.Restaurant, Icons.Outlined.Restaurant),
    NavTab("Cart", Icons.Filled.ShoppingBag, Icons.Outlined.ShoppingBag),
    NavTab("Profile", Icons.Filled.Person, Icons.Outlined.Person),
)

@Composable
private fun TwiggyRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            AuthenticatedShell(uid = uid)
        }
    }
}

@Composable
private fun AuthenticatedShell(uid: String) {
    val context = LocalContext.current
    val application = context.applicationContext as android.app.Application
    val viewModel: TwiggyViewModel = viewModel(
        key = uid,
        factory = TwiggyViewModel.provideFactory(application, uid),
    )
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val confirmations by viewModel.confirmations.collectAsStateWithLifecycle()
    val orders by viewModel.orders.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val restaurants by viewModel.restaurants.collectAsStateWithLifecycle()
    val totalDishes by viewModel.totalDishCount.collectAsStateWithLifecycle()
    val filteredRestaurants by viewModel.filteredRestaurants.collectAsStateWithLifecycle()
    val selectedRest by viewModel.selectedRestaurant.collectAsStateWithLifecycle()
    val selectedDishes by viewModel.selectedRestaurantDishes.collectAsStateWithLifecycle()
    val filters by viewModel.exploreFilters.collectAsStateWithLifecycle()
    val genieState by viewModel.genieState.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val evalReport by viewModel.latestEvalReport.collectAsStateWithLifecycle()
    val isRunningEval by viewModel.isRunningEval.collectAsStateWithLifecycle()
    val evalTokenPreview by viewModel.evalTokenPreview.collectAsStateWithLifecycle()
    val evalIntents by viewModel.evalIntents.collectAsStateWithLifecycle()
    val simSpeed by viewModel.simulationSpeed.collectAsStateWithLifecycle()
    val inFlightDishIds by viewModel.inFlightDishIds.collectAsStateWithLifecycle()
    val paymentState by viewModel.paymentState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var cartSection by remember { mutableIntStateOf(0) }
    val cartCount = cartItems.sumOf { it.quantity }

    LaunchedEffect(banner) {
        if (banner != null) {
            delay(4500L)
            viewModel.dismissBanner()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), thickness = 0.5.dp)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            tonalElevation = 2.dp,
                        ) {
                            APP_TABS.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    icon = {
                                        if (idx == 2 && cartCount > 0) {
                                            BadgedBox(badge = { Badge { Text("$cartCount") } }) {
                                                Icon(if (selectedTab == idx) tab.activeIcon else tab.inactiveIcon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(if (selectedTab == idx) tab.activeIcon else tab.inactiveIcon, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail) {
                    NavigationRail {
                        APP_TABS.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {
                                    if (idx == 2 && cartCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$cartCount") } }) {
                                            Icon(if (selectedTab == idx) tab.activeIcon else tab.inactiveIcon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(if (selectedTab == idx) tab.activeIcon else tab.inactiveIcon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Crossfade(
                        targetState = selectedTab,
                        animationSpec = tween(durationMillis = 180),
                        label = "tab_crossfade",
                    ) { tabIndex ->
                        when (tabIndex) {
                            0 -> GenieChatScreen(
                                profile = profile,
                                messages = chatMessages,
                                genieState = genieState,
                                cartItems = cartItems,
                                confirmations = confirmations,
                                orders = orders,
                                onSend = viewModel::sendChatMessage,
                                onClearChat = viewModel::clearChat,
                                onConfirmOrder = { cid -> viewModel.confirmAndPlaceOrder(cid, false) },
                                onSecondConfirmOrder = { cid -> viewModel.markSecondConfirmed(cid) },
                                onCancelOrder = viewModel::cancelOrder,
                                onOpenCartTab = {
                                    cartSection = 0
                                    selectedTab = 2
                                },
                                paymentSummary = paymentState.safeSummary(),
                            )
                            1 -> ExploreScreen(
                                profile = profile,
                                filters = filters,
                                filteredRestaurants = filteredRestaurants,
                                totalRestaurants = restaurants.size,
                                totalDishes = totalDishes,
                            selectedRestaurant = selectedRest,
                            selectedDishes = selectedDishes,
                            cartItems = cartItems,
                            inFlightDishIds = inFlightDishIds,
                            inlineFeedback = banner,
                            onDismissFeedback = viewModel::dismissBanner,
                            onUpdateFilters = viewModel::updateFilters,
                            onOpenMenu = viewModel::openRestaurantMenu,
                            onCloseMenu = viewModel::closeRestaurantMenu,
                            onAddDish = { dishId ->
                                viewModel.addDishToCart(dishId, 1) {
                                    viewModel.closeRestaurantMenu()
                                    cartSection = 0
                                    selectedTab = 2
                                }
                            },
                            onReplaceCartAndAddDish = { dishId ->
                                viewModel.replaceCartAndAddDish(dishId, 1) {
                                    viewModel.closeRestaurantMenu()
                                    cartSection = 0
                                    selectedTab = 2
                                }
                            },
                            onUnlockAndAddDish = { dishId, newDiet, removeAllergens, newCity, replaceExistingCart ->
                                viewModel.updatePreferencesAndAddDish(
                                    dishId = dishId,
                                    newDiet = newDiet,
                                    removeAllergens = removeAllergens,
                                    newCity = newCity,
                                    replaceExistingCart = replaceExistingCart,
                                ) {
                                    viewModel.closeRestaurantMenu()
                                    cartSection = 0
                                    selectedTab = 2
                                }
                            },
                            onSwitchCity = viewModel::switchDeliveryCity,
                            onOpenCartTab = {
                                viewModel.closeRestaurantMenu()
                                cartSection = 0
                                selectedTab = 2
                            },
                        )
                        2 -> CartOrdersScreen(
                            uid = uid,
                            cartItems = cartItems,
                            confirmations = confirmations,
                            orders = orders,
                            paymentState = paymentState,
                            simulationSpeed = simSpeed,
                            selectedSection = cartSection,
                            onSelectSection = { cartSection = it },
                            onUpdateQuantity = viewModel::updateCartQuantity,
                            onUpdatePaymentState = viewModel::updatePaymentState,
                            onClearCart = viewModel::clearCart,
                            onPreviewOrder = { viewModel.previewCurrentOrder(pushToChat = true) },
                            onConfirmOrder = { cid ->
                                viewModel.confirmAndPlaceOrder(cid, false) {
                                    cartSection = 1
                                }
                            },
                            onSecondConfirmOrder = { cid ->
                                viewModel.markSecondConfirmed(cid) {
                                    cartSection = 1
                                }
                            },
                            onCancelOrder = viewModel::cancelOrder,
                            onChangeSimSpeed = viewModel::setSimulationSpeed,
                            onAskHelp = { prompt ->
                                selectedTab = 0
                                viewModel.sendChatMessage(prompt)
                            },
                            onExplore = { selectedTab = 1 },
                        )
                        3 -> ProfileEvalsScreen(
                            profile = profile,
                            evalReport = evalReport,
                            isRunningEval = isRunningEval,
                            evalTokenPreview = evalTokenPreview,
                            onSaveProfile = viewModel::saveProfile,
                            onRunEval = viewModel::runEvalSuite,
                            onSimulateEvalToken = viewModel::simulateEvalTokenContract,
                            onImportDataset = viewModel::importDatasetFromUri,
                            onImportDatasetText = viewModel::importDatasetFromText,
                            onSignOut = {
                                viewModel.orderSimulator.stopAll()
                                signOutUser(credentialManager, scope)
                            },
                                totalRestaurants = restaurants.size,
                                totalDishes = totalDishes,
                                totalIntents = evalIntents.size,
                                onReloadOfficialCatalog = viewModel::reloadOfficialCatalog,
                            )
                        }
                    }

                    // Global guardrail feedback toast/banner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = banner != null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        banner?.let { activeBanner ->
                            Surface(
                                color = if (activeBanner.isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                shadowElevation = 4.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                ) {
                                    Text(
                                        text = if (activeBanner.safetyTag != null) "[${activeBanner.safetyTag}] ${activeBanner.message}" else activeBanner.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (activeBanner.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    IconButton(onClick = viewModel::dismissBanner) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Dismiss notification",
                                            tint = if (activeBanner.isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
