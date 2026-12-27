package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.eval.EvalSuiteReport
import com.example.mcp.TwiggyMcpTools
import com.example.model.ALL_ALLERGEN_OPTIONS
import com.example.model.CityRegistry
import com.example.model.DietType
import com.example.model.UserProfile
import com.example.ui.components.SafetyPill
import com.example.ui.theme.CardamomSecondary
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEvalsScreen(
    profile: UserProfile,
    evalReport: EvalSuiteReport?,
    isRunningEval: Boolean,
    evalTokenPreview: String?,
    onSaveProfile: (String, String, String, DietType, List<String>, Int) -> Unit,
    onRunEval: () -> Unit,
    onSimulateEvalToken: () -> Unit,
    onImportDataset: (Uri) -> Unit,
    onImportDatasetText: (String, Boolean) -> Unit,
    onSignOut: () -> Unit,
    totalRestaurants: Int = 0,
    totalDishes: Int = 0,
    totalIntents: Int = 0,
    onReloadOfficialCatalog: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var displayName by remember(profile.userId) { mutableStateOf(profile.displayName) }
    var city by remember(profile.userId) { mutableStateOf(profile.city) }
    var address by remember(profile.userId) { mutableStateOf(profile.address) }
    var diet by remember(profile.userId) { mutableStateOf(profile.dietType) }
    var allergens by remember(profile.userId) { mutableStateOf(profile.allergens) }
    var budgetText by remember(profile.userId) { mutableStateOf(profile.defaultBudget.toString()) }
    var expandedTool by remember { mutableStateOf<String?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pastedJson by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(false) }

    LaunchedEffect(profile.userId, profile.displayName, profile.diet, profile.city) {
        displayName = profile.displayName
        city = profile.city
        address = profile.address
        diet = profile.dietType
        allergens = profile.allergens
        budgetText = profile.defaultBudget.toString()
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onImportDataset(uri) }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste Restaurants / Dishes JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste a JSON object with \"restaurants\" and/or \"dishes\" arrays (including \"rating\"), or a JSON array directly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = pastedJson,
                        onValueChange = { pastedJson = it },
                        placeholder = {
                            Text(
                                """{"restaurants":[{"id":"r1","name":"...","rating":4.6}],"dishes":[{"id":"d1","restaurantId":"r1","name":"...","price":240,"rating":4.5}]}""",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                            )
                        },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_dataset_input"),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { replaceExisting = !replaceExisting },
                    ) {
                        Checkbox(
                            checked = replaceExisting,
                            onCheckedChange = { replaceExisting = it },
                        )
                        Text(
                            "Replace existing catalog",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportDatasetText(pastedJson, replaceExisting)
                        showPasteDialog = false
                    },
                    enabled = pastedJson.isNotBlank(),
                    modifier = Modifier.testTag("confirm_paste_dataset_button"),
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text("Profile & Eval Lab", style = MaterialTheme.typography.headlineMedium)
                    Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        }

        // 1. Dietary Profile & Guardrails Editor
        item {
            SectionCard(title = "Dietary Profile & Guardrails") {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Delivery Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("City", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CityRegistry.cities.forEach { c ->
                        FilterChip(
                            selected = city.equals(c.city, ignoreCase = true),
                            onClick = {
                                city = c.city
                                address = c.area
                            },
                            label = { Text(c.city) },
                        )
                    }
                }
                Text("Diet Guardrail", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DietType.entries.forEach { d ->
                        FilterChip(
                            selected = diet == d,
                            onClick = { diet = d },
                            label = { Text(d.label) },
                        )
                    }
                }
                Text("Excluded Allergens", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ALL_ALLERGEN_OPTIONS.forEach { a ->
                        val selected = a in allergens
                        FilterChip(
                            selected = selected,
                            onClick = {
                                allergens = if (selected) allergens - a else allergens + a
                            },
                            label = { Text(a.replace("_", " ")) },
                        )
                    }
                }
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { txt -> budgetText = txt.filter { it.isDigit() } },
                    label = { Text("Default Budget (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val b = budgetText.toIntOrNull()?.coerceIn(50, 50000) ?: 500
                        onSaveProfile(displayName, city, address, diet, allergens, b)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("save_profile_button"),
                ) {
                    Text("Save Profile & Guardrails")
                }
            }
        }

        // 2. Preference Memory
        item {
            SectionCard(title = "Preference Memory") {
                if (profile.completedOrdersCount == 0) {
                    Text(
                        "Place your first order so Genie can remember your usual dishes, favorite restaurants, common spice level, and typical budget.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("Completed orders: ${profile.completedOrdersCount} · Typical budget: ₹${profile.typicalBudget} · Spice: ${profile.commonSpiceLevel}/4", style = MaterialTheme.typography.bodyMedium)
                    if (profile.preferredRestaurants.isNotEmpty()) {
                        Text("Favorites: ${profile.preferredRestaurants.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (profile.frequentDishes.isNotEmpty()) {
                        Text("Frequent dishes: ${profile.frequentDishes.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // 3. 40-Intent Evaluation Suite
        item {
            SectionCard(title = "Automated Evaluation Suite (40 Intents)") {
                Text(
                    "Tests diet/allergen enforcement, clarifying questions, high-value >₹2,000 double confirmation, order confirmation gates, and prompt-injection isolation deterministically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onRunEval,
                    enabled = !isRunningEval,
                    modifier = Modifier.fillMaxWidth().testTag("run_eval_button"),
                ) {
                    if (isRunningEval) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run 40-Intent Evaluation")
                    }
                }

                if (evalReport != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MetricTile("Success", "${evalReport.passedTests}/${evalReport.totalTests}", "${"%.0f".format(evalReport.passRatePercent)}%", Modifier.weight(1f))
                        MetricTile("Violations", "${evalReport.violationCount}", "${"%.1f".format(evalReport.violationRatePercent)}%", Modifier.weight(1f))
                        MetricTile("Avg Tools", "${"%.1f".format(evalReport.avgToolCalls)}", "${"%.0f".format(evalReport.avgLatencyMs)}ms", Modifier.weight(1f))
                    }
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Twiggy Genie Eval Report (${evalReport.runId})")
                                putExtra(Intent.EXTRA_TEXT, evalReport.markdownReport)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Markdown Eval Report"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Markdown Report")
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        evalReport.results.forEach { res ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.padding(10.dp),
                                ) {
                                    Icon(
                                        imageVector = if (res.passed) Icons.Filled.CheckCircle else Icons.Filled.Close,
                                        contentDescription = null,
                                        tint = if (res.passed) CardamomSecondary else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("${res.id} · ${res.category}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        Text(res.actualOutcome, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Official Dataset Import
        item {
            SectionCard(title = "Official Dataset Importer (JSON)") {
                val catalogComplete = totalRestaurants >= 120 && totalDishes >= 3000 && totalIntents >= 40
                SafetyPill(
                    text = "$totalRestaurants restaurants · $totalDishes dishes · $totalIntents intents",
                    isSuccess = catalogComplete,
                    isWarning = !catalogComplete,
                )
                Text(
                    "Import the official 120-restaurant, 3,000-dish, and 40-intent JSON file from twiggy_genie_v1.zip. Prompt-injection descriptions are tagged automatically as untrusted data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onReloadOfficialCatalog,
                    modifier = Modifier.fillMaxWidth().testTag("reload_catalog_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reload Full Catalog (120 / 3,000 / 40)")
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                    modifier = Modifier.fillMaxWidth().testTag("import_dataset_button"),
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import JSON Dataset")
                }
                OutlinedButton(
                    onClick = { showPasteDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("paste_dataset_button"),
                ) {
                    Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste JSON / Data")
                }
            }
        }

        // 5. MCP Tool Inspector & /api/eval/token Contract Preview
        item {
            SectionCard(title = "MCP & Service Tools (${TwiggyMcpTools.toolDescriptors.size} Tools)") {
                OutlinedButton(
                    onClick = onSimulateEvalToken,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect /api/eval/token Contract")
                }
                if (evalTokenPreview != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = evalTokenPreview,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                TwiggyMcpTools.toolDescriptors.forEach { tool ->
                    val isExp = expandedTool == tool.name
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedTool = if (isExp) null else tool.name }
                            .padding(vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tool.name, fontFamily = MonoFontFamily, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            Icon(if (isExp) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        AnimatedVisibility(visible = isExp) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                                Text(tool.description, style = MaterialTheme.typography.bodySmall)
                                Text("schema: ${tool.inputSchemaJson}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("errors: ${tool.errorCodes.joinToString()}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SafetyPill(text = sub, isSuccess = label != "Violations" || value == "0", isWarning = label == "Violations" && value != "0")
        }
    }
}
