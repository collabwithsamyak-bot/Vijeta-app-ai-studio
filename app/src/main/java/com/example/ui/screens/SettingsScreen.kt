package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: String,
    languageMode: String,
    fontSizeSp: Float,
    dailyTarget: Int,
    markingScheme: String,
    onThemeChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onDailyTargetChange: (Int) -> Unit,
    onMarkingSchemeChange: (String) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("सेटिंग्स (Settings)", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsCard(title = "थीम (Theme)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SYSTEM" to "सिस्टम", "LIGHT" to "लाइट", "DARK" to "डार्क").forEach { (key, label) ->
                        FilterChip(
                            selected = themeMode == key,
                            onClick = { onThemeChange(key) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            SettingsCard(title = "भाषा (Language)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("HI" to "हिन्दी (Default)", "EN" to "English").forEach { (key, label) ->
                        FilterChip(
                            selected = languageMode == key,
                            onClick = { onLanguageChange(key) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            SettingsCard(title = "पढ़ने का फ़ॉन्ट आकार: ${fontSizeSp.toInt()} sp") {
                Slider(
                    value = fontSizeSp,
                    onValueChange = onFontSizeChange,
                    valueRange = 13f..26f,
                    steps = 12
                )
            }

            SettingsCard(title = "दैनिक प्रश्न लक्ष्य (Daily Target)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 25, 50, 100).forEach { target ->
                        FilterChip(
                            selected = dailyTarget == target,
                            onClick = { onDailyTargetChange(target) },
                            label = { Text("$target Qs") }
                        )
                    }
                }
            }

            SettingsCard(title = "अंकन योजना (Marking Scheme)") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = markingScheme == "RPSC_2_NEG_2_3",
                        onClick = { onMarkingSchemeChange("RPSC_2_NEG_2_3") },
                        label = { Text("RPSC (+2.0 सही / -0.67 गलत)") }
                    )
                    FilterChip(
                        selected = markingScheme == "SIMPLE_1_0",
                        onClick = { onMarkingSchemeChange("SIMPLE_1_0") },
                        label = { Text("अभ्यास (+1.0 सही / 0 गलत)") }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
