package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.TargetExamProfile
import com.example.core.Taxonomy
import com.example.core.ThemeMode
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer

private val AVAILABLE_EXAMS = listOf(
    "ras" to "RAS",
    "psi" to "PSI",
    "cet" to "CET",
    "patwar" to "पटवारी",
    "reet" to "REET",
    "ldc" to "LDC",
    "grade_teacher" to "ग्रेड शिक्षक",
    "constable" to "कॉन्स्टेबल"
)

private val DAILY_GOALS = listOf(15, 25, 50, 100)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostLoginOnboardingDialog(
    initialExams: List<String>,
    initialGoal: Int,
    initialProfile: TargetExamProfile,
    onComplete: (selectedExams: List<String>, dailyGoal: Int, profile: TargetExamProfile) -> Unit,
    onSkip: () -> Unit
) {
    var chosenExams by remember(initialExams) {
        mutableStateOf(if (initialExams.isEmpty()) setOf("ras", "cet") else initialExams.toSet())
    }
    var chosenGoal by remember(initialGoal) {
        mutableIntStateOf(if (initialGoal in DAILY_GOALS) initialGoal else 25)
    }
    var chosenProfile by remember(initialProfile) { mutableStateOf(initialProfile) }

    AlertDialog(
        onDismissRequest = onSkip,
        title = {
            Text(
                text = "अपनी परीक्षा तैयारी सेट करें",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "लक्ष्य परीक्षाएँ चुनें (एक या अधिक):",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AVAILABLE_EXAMS.forEach { (id, label) ->
                        val selected = id in chosenExams
                        FilterChip(
                            selected = selected,
                            onClick = {
                                chosenExams = if (selected && chosenExams.size > 1) {
                                    chosenExams - id
                                } else {
                                    chosenExams + id
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("onboarding_exam_$id")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Text(
                    text = "मॉक टेस्ट पैटर्न:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TargetExamProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = chosenProfile == profile,
                            onClick = { chosenProfile = profile },
                            label = { Text(profile.shortBadgeHi) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Text(
                    text = "दैनिक प्रश्न लक्ष्य:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DAILY_GOALS.forEach { goal ->
                        FilterChip(
                            selected = chosenGoal == goal,
                            onClick = { chosenGoal = goal },
                            label = { Text("$goal") },
                            modifier = Modifier.weight(1f).testTag("onboarding_goal_$goal")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onComplete(chosenExams.toList(), chosenGoal, chosenProfile) },
                modifier = Modifier.testTag("onboarding_complete_button")
            ) {
                Text("शुरू करें")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onSkip,
                modifier = Modifier.testTag("onboarding_skip_button")
            ) {
                Text("छोड़ें")
            }
        }
    )
}

@Composable
fun SessionConflictDialog(
    onClaimDevice: () -> Unit,
    onSignOut: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("अन्य डिवाइस पर सत्र सक्रिय") },
        text = {
            Text(
                text = "यह खाता किसी अन्य डिवाइस पर सक्रिय है। सुरक्षित प्रगति सिंक के लिए एक समय में एक डिवाइस पर ही सत्र सक्रिय रहता है।",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onClaimDevice,
                modifier = Modifier.testTag("session_claim_device_button")
            ) {
                Text("इस डिवाइस पर जारी रखें")
            }
        },
        dismissButton = {
            TextButton(onClick = onSignOut) {
                Text("साइन आउट")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSheetDialog(
    themeMode: ThemeMode,
    targetExamProfile: TargetExamProfile,
    selectedExams: List<String>,
    dailyQuestionGoal: Int,
    positiveMarks: Double,
    negativeMarks: Double,
    remindersEnabled: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectTargetExam: (TargetExamProfile) -> Unit,
    onUpdateSelectedExams: (List<String>) -> Unit,
    onSelectDailyGoal: (Int) -> Unit,
    onSetMarkingScheme: (Double, Double) -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteStepOne by remember { mutableStateOf(false) }
    var showDeleteStepTwo by remember { mutableStateOf(false) }
    var customPosText by remember(positiveMarks) { mutableStateOf(Taxonomy.formatMarksValue(positiveMarks)) }
    var customNegText by remember(negativeMarks) { mutableStateOf(if (negativeMarks == 0.0) "0" else "%.2f".format(negativeMarks)) }
    var markingError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("सेटिंग्स एवं प्राथमिकताएँ", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag("settings_dialog_content"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("थीम मोड (Theme)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        ThemeMode.SYSTEM to "सिस्टम",
                        ThemeMode.DARK to "डार्क",
                        ThemeMode.LIGHT to "लाइट"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.weight(1f).testTag("settings_theme_${mode.name}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Text("अंकन प्रणाली (Marking Scheme)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = kotlin.math.abs(positiveMarks - 2.0) < 0.01 && kotlin.math.abs(negativeMarks - (2.0 / 3.0)) < 0.02,
                        onClick = {
                            markingError = null
                            onSetMarkingScheme(2.0, 2.0 / 3.0)
                        },
                        label = { Text("+2 / -⅔ (RPSC)") },
                        modifier = Modifier.testTag("settings_preset_rpsc")
                    )
                    FilterChip(
                        selected = kotlin.math.abs(positiveMarks - 1.0) < 0.01 && kotlin.math.abs(negativeMarks - (1.0 / 3.0)) < 0.02,
                        onClick = {
                            markingError = null
                            onSetMarkingScheme(1.0, 1.0 / 3.0)
                        },
                        label = { Text("+1 / -⅓ (RSSB)") },
                        modifier = Modifier.testTag("settings_preset_rssb")
                    )
                    FilterChip(
                        selected = kotlin.math.abs(positiveMarks - 2.0) < 0.01 && kotlin.math.abs(negativeMarks) < 0.01,
                        onClick = {
                            markingError = null
                            onSetMarkingScheme(2.0, 0.0)
                        },
                        label = { Text("+2 / 0 (बिना नेगेटिव)") },
                        modifier = Modifier.testTag("settings_preset_none")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customPosText,
                        onValueChange = { customPosText = it },
                        label = { Text("सही (+)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customNegText,
                        onValueChange = { customNegText = it },
                        label = { Text("गलत (-)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val p = customPosText.trim().toDoubleOrNull()
                            val n = customNegText.trim().toDoubleOrNull()
                            if (p == null || n == null || p !in 0.5..10.0 || n < 0.0 || n > p) {
                                markingError = "सही अंक 0.5-10 व गलत 0 से सही के बीच रखें।"
                            } else {
                                markingError = null
                                onSetMarkingScheme(p, n)
                            }
                        }
                    ) {
                        Text("लागू")
                    }
                }
                if (markingError != null) {
                    Text(markingError!!, style = MaterialTheme.typography.labelSmall, color = VijetaError)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Text("दैनिक प्रश्न लक्ष्य", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DAILY_GOALS.forEach { goal ->
                        FilterChip(
                            selected = dailyQuestionGoal == goal,
                            onClick = { onSelectDailyGoal(goal) },
                            label = { Text("$goal") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("लक्ष्य परीक्षा पैटर्न", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TargetExamProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = targetExamProfile == profile,
                            onClick = { onSelectTargetExam(profile) },
                            label = { Text(profile.shortBadgeHi) }
                        )
                    }
                }

                Text("चयनित परीक्षाएँ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AVAILABLE_EXAMS.forEach { (id, label) ->
                        val active = id in selectedExams
                        FilterChip(
                            selected = active,
                            onClick = {
                                val next = if (active && selectedExams.size > 1) selectedExams - id else (selectedExams + id).distinct()
                                onUpdateSelectedExams(next)
                            },
                            label = { Text(label) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("अभ्यास स्मरण प्राथमिकता", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("दैनिक अभ्यास लक्ष्य याद रखने की स्थिति", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = remindersEnabled,
                        onCheckedChange = onToggleReminders,
                        modifier = Modifier.testTag("settings_reminders_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                OutlinedButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "VIJETA ऐप पर RPSC एवं RSSB राजस्थान सामान्य ज्ञान का सटीक अभ्यास करें — हिंदी-प्रथम टेस्ट, नोट्स और फ्लैशकार्ड्स।"
                            )
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "VIJETA साझा करें"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("settings_refer_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("VIJETA मित्रों के साथ साझा करें")
                }

                OutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("settings_privacy_button")
                ) {
                    Icon(Icons.Filled.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("गोपनीयता नीति व नियम (Privacy Policy)")
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = VijetaErrorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, VijetaError.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("साइन आउट करें")
                        }
                        Button(
                            onClick = { showDeleteStepOne = true },
                            colors = ButtonDefaults.buttonColors(containerColor = VijetaError),
                            modifier = Modifier.fillMaxWidth().testTag("settings_delete_account_button")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("खाता स्थायी रूप से हटाएं")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("बंद करें") }
        }
    )

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showDeleteStepOne) {
        AlertDialog(
            onDismissRequest = { showDeleteStepOne = false },
            title = { Text("खाता हटाने की पुष्टि (चरण 1/2)") },
            text = {
                Text(
                    text = "खाता हटाने पर आपकी प्रोफ़ाइल, टेस्ट इतिहास, गलत प्रश्न बैंक, बुकमार्क और फ्लैशकार्ड प्रगति स्थायी रूप से मिटा दी जाएगी। क्या आप आगे बढ़ना चाहते हैं?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteStepOne = false
                        showDeleteStepTwo = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VijetaError),
                    modifier = Modifier.testTag("delete_account_confirm_step1")
                ) {
                    Text("हाँ, आगे बढ़ें")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteStepOne = false }) { Text("रद्द करें") }
            }
        )
    }

    if (showDeleteStepTwo) {
        AlertDialog(
            onDismissRequest = { showDeleteStepTwo = false },
            title = { Text("अंतिम पुष्टि (चरण 2/2)") },
            text = {
                Text("यह कार्रवाई पूर्ववत नहीं की जा सकती। आपका सारा क्लाउड व स्थानीय डेटा तुरंत हटा दिया जाएगा।")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteStepTwo = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VijetaError),
                    modifier = Modifier.testTag("delete_account_confirm_step2")
                ) {
                    Text("स्थायी रूप से हटाएं")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteStepTwo = false }) { Text("वापस जाएं") }
            }
        )
    }
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("गोपनीयता नीति व शर्तें (Privacy Policy & Terms)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "1. खाता व प्रमाणीकरण: Google Sign-In के माध्यम से आपका नाम, ईमेल और यूज़र आईडी सुरक्षित प्रगति सिंक के लिए उपयोग की जाती है।",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "2. परीक्षा प्रगति: आपके टेस्ट परिणाम, गलत प्रश्न बैंक, बुकमार्क और लक्ष्य प्राथमिकताएँ Firebase Firestore व स्थानीय Room डेटाबेस में सुरक्षित रहती हैं।",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "3. विज्ञापन नीति: होम व अभ्यास स्क्रीन पर केवल नॉन-इंट्रूसिव बैनर तथा टेस्ट सबमिट के बाद सीमित अंतराल वाले विज्ञापन दिखाए जा सकते हैं। सक्रिय टेस्ट के दौरान कोई विज्ञापन नहीं दिखता।",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "4. डेटा हटाने का अधिकार: आप सेटिंग्स > 'खाता स्थायी रूप से हटाएं' विकल्प द्वारा अपना संपूर्ण डेटा कभी भी स्थायी रूप से हटा सकते हैं।",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("समझ गया") }
        }
    )
}
