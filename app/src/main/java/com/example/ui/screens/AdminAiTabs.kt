package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.Taxonomy
import com.example.data.remote.AiExamJob
import com.example.data.remote.AiPatternBlueprint
import com.example.data.remote.api.GroundingCitationDto
import com.example.ui.theme.VijetaError
import com.example.ui.theme.VijetaErrorContainer
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaSuccessContainer
import com.example.ui.theme.VijetaTertiary
import com.example.ui.theme.VijetaTertiaryContainer
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AiPipelineUiState

@Composable
fun AdminAiBrainTab(
    adminViewModel: AdminViewModel,
    aiState: AiPipelineUiState,
    aiExamJobs: List<AiExamJob>,
    blueprints: List<AiPatternBlueprint>,
    groundedCitations: List<GroundingCitationDto> = emptyList()
) {
    AdminAiBrainContent(
        aiState = aiState,
        aiExamJobs = aiExamJobs,
        blueprints = blueprints,
        groundedCitations = groundedCitations,
        onClearAiState = { adminViewModel.clearAiState() },
        onRunExamExtraction = { name, year, shift, src, text, keyText, bmp, pdfBytes, pdfName ->
            adminViewModel.runExamPaperExtraction(
                examName = name,
                examYear = year,
                paperShift = shift,
                source = src,
                rawText = text,
                answerKeyText = keyText,
                imageBitmap = bmp,
                pdfBytes = pdfBytes,
                pdfFilename = pdfName
            )
        },
        onGenerateMcqs = { sid, count -> adminViewModel.generatePatternMatchedMcqs(sid, count) },
        onGenerateGroundedCurrentAffairs = { sid, topic, count ->
            adminViewModel.generateGroundedCurrentAffairs(sid, topic, count)
        },
        onApproveBlueprint = { bp -> adminViewModel.approveBlueprint(bp) },
        onRetryJob = { job -> adminViewModel.retryAiExamJob(job) }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAiBrainContent(
    aiState: AiPipelineUiState,
    aiExamJobs: List<AiExamJob>,
    blueprints: List<AiPatternBlueprint>,
    groundedCitations: List<GroundingCitationDto> = emptyList(),
    onClearAiState: () -> Unit,
    onRunExamExtraction: (
        examName: String,
        examYear: String,
        paperShift: String,
        source: String,
        rawText: String,
        answerKeyText: String,
        imageBitmap: Bitmap?,
        pdfBytes: ByteArray?,
        pdfFilename: String
    ) -> Unit,
    onGenerateMcqs: (subjectId: String, count: Int) -> Unit,
    onGenerateGroundedCurrentAffairs: (subjectId: String, topicHi: String, count: Int) -> Unit = { _, _, _ -> },
    onApproveBlueprint: (AiPatternBlueprint) -> Unit,
    onRetryJob: (AiExamJob) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var examName by remember { mutableStateOf("") }
    var examYear by remember { mutableStateOf("2024") }
    var paperShift by remember { mutableStateOf("Shift 1") }
    var source by remember { mutableStateOf("RPSC / RSSB Official") }
    var rawText by remember { mutableStateOf("") }
    var answerKeyText by remember { mutableStateOf("") }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var selectedPdfName by remember { mutableStateOf("") }

    var genSubjectId by remember { mutableStateOf(Taxonomy.SUBJECTS.first().id) }
    var genCount by remember { mutableIntStateOf(5) }
    var groundedTopic by remember { mutableStateOf("राजस्थान के नए जिले एवं संभाग अद्यतन") }
    var groundedCount by remember { mutableIntStateOf(5) }

    val activeBlueprint = remember(blueprints) { blueprints.firstOrNull { it.status == "APPROVED" } }
    val candidateBlueprints = remember(blueprints) {
        blueprints.filter { it.id != activeBlueprint?.id }
    }
    var compareTargetId by remember(candidateBlueprints) {
        mutableStateOf(candidateBlueprints.firstOrNull()?.id)
    }
    val compareTarget = candidateBlueprints.firstOrNull { it.id == compareTargetId } ?: candidateBlueprints.firstOrNull()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedBitmap = decodeScaledBitmap(context, uri, maxDimension = 1600)
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                val name = resolveDisplayName(context, uri) ?: "exam_paper.pdf"
                bytes to name
            }.onSuccess { (bytes, name) ->
                if (bytes != null && bytes.isNotEmpty()) {
                    selectedPdfBytes = bytes
                    selectedPdfName = name
                }
            }
        }
    }

    val paperTextDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    rawText = text.take(28000)
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("ai_brain_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (aiState !is AiPipelineUiState.Idle) {
            item {
                val (bg, fg, text) = when (aiState) {
                    is AiPipelineUiState.Running -> Triple(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer,
                        aiState.messageHi
                    )
                    is AiPipelineUiState.Success -> Triple(VijetaSuccessContainer, VijetaSuccess, aiState.messageHi)
                    is AiPipelineUiState.Error -> Triple(VijetaErrorContainer, VijetaError, aiState.message)
                    AiPipelineUiState.Idle -> Triple(Color.Transparent, Color.Transparent, "")
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bg,
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (aiState is AiPipelineUiState.Running) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
                        }
                        Text(text, style = MaterialTheme.typography.bodySmall, color = fg, modifier = Modifier.weight(1f))
                        if (aiState !is AiPipelineUiState.Running) {
                            TextButton(onClick = onClearAiState) { Text("बंद") }
                        }
                    }
                }
            }
        }

        // Section 1: Exam Paper Upload (PDF / Image / Text / JSON)
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("परीक्षा पेपर अपलोड व AI निष्कर्षण", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "RPSC/RSSB प्रश्न पत्र का PDF, छवि, टेक्स्ट या JSON अपलोड करें — AI पृष्ठ संदर्भ सहित प्रश्न निकालेगा, ब्लूप्रिंट बनाएगा और अनुपलब्ध तथ्यों के लिए नोट्स गैप सुझाएगा।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = examName,
                            onValueChange = { examName = it },
                            label = { Text("परीक्षा नाम (जैसे RAS Pre)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f).testTag("ai_exam_name_input")
                        )
                        OutlinedTextField(
                            value = examYear,
                            onValueChange = { examYear = it },
                            label = { Text("वर्ष") },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f).testTag("ai_exam_year_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = paperShift,
                            onValueChange = { paperShift = it },
                            label = { Text("शिफ्ट / पेपर") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = source,
                            onValueChange = { source = it },
                            label = { Text("स्रोत") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = answerKeyText,
                        onValueChange = { answerKeyText = it },
                        label = { Text("आधिकारिक उत्तर कुंजी (वैकल्पिक)") },
                        placeholder = { Text("जैसे: 1-B, 2-C, 3-A (अस्पष्ट उत्तर स्वतः संदिग्ध चिह्नित होंगे)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it },
                        label = { Text("प्रश्न पत्र टेक्स्ट / JSON") },
                        placeholder = { Text("यहाँ प्रश्न पत्र का टेक्स्ट/JSON पेस्ट करें या नीचे PDF/फ़ाइल/छवि चुनें...") },
                        minLines = 3,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth().testTag("ai_exam_raw_text_input")
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp).testTag("ai_pick_paper_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF अपलोड", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp).testTag("ai_pick_paper_image_button")
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("छवि चुनें", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { paperTextDocLauncher.launch(arrayOf("text/plain", "application/json")) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp).testTag("ai_pick_paper_text_button")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("TXT / JSON", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (selectedPdfBytes != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = VijetaError)
                                Text(
                                    text = "PDF संलग्न: $selectedPdfName (${(selectedPdfBytes!!.size / 1024).coerceAtLeast(1)} KB)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { selectedPdfBytes = null; selectedPdfName = "" }) {
                                    Text("हटाएं")
                                }
                            }
                        }
                    }

                    if (selectedBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    bitmap = selectedBitmap!!.asImageBitmap(),
                                    contentDescription = "चयनित परीक्षा पेपर छवि",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(56.dp)
                                )
                                Text(
                                    text = "पेपर छवि संलग्न है (${selectedBitmap!!.width}x${selectedBitmap!!.height})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { selectedBitmap = null }) { Text("हटाएं") }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onRunExamExtraction(
                                examName,
                                examYear,
                                paperShift,
                                source,
                                rawText,
                                answerKeyText,
                                selectedBitmap,
                                selectedPdfBytes,
                                selectedPdfName
                            )
                        },
                        enabled = aiState !is AiPipelineUiState.Running,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_extract_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("AI पेपर विश्लेषण प्रारंभ करें")
                    }
                }
            }
        }

        // Section 2: Pattern-Matched Grounded MCQ Generator
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("पैटर्न-आधारित नए AI MCQ निर्माण", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "अनुमोदित नोट्स, सक्रिय ब्लूप्रिंट, टॉपिक भारांक व कठिनाई वितरण के आधार पर ग्राउंडेड व डुप्लिकेट-मुक्त प्रश्न तैयार करें।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Taxonomy.SUBJECTS.forEach { subject ->
                            FilterChip(
                                selected = genSubjectId == subject.id,
                                onClick = { genSubjectId = subject.id },
                                label = { Text(subject.shortTitleHi) }
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("प्रश्नों की संख्या:", style = MaterialTheme.typography.labelLarge)
                        listOf(5, 10, 15).forEach { cnt ->
                            FilterChip(
                                selected = genCount == cnt,
                                onClick = { genCount = cnt },
                                label = { Text("$cnt") }
                            )
                        }
                    }

                    Button(
                        onClick = { onGenerateMcqs(genSubjectId, genCount) },
                        enabled = aiState !is AiPipelineUiState.Running,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_generate_mcqs_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${Taxonomy.getSubject(genSubjectId)?.shortTitleHi} के $genCount नए प्रश्न बनाएं")
                    }
                }
            }
        }

        // Section 2b: Web-Grounded Current Affairs / GK Generator (Google Search Tool)
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "वेब-ग्राउंडेड करंट अफेर्स / GK निर्माण (Google Search)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "सर्वर Gemini + Google Search से ताज़ा राजस्थान GK प्रश्न और सत्यापित स्रोत लिंक समीक्षा कतार में जोड़ें।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = groundedTopic,
                        onValueChange = { groundedTopic = it },
                        label = { Text("प्रकरण / समसामयिक विषय") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_grounded_topic_input")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("संख्या:", style = MaterialTheme.typography.labelLarge)
                        listOf(3, 5, 8).forEach { cnt ->
                            FilterChip(
                                selected = groundedCount == cnt,
                                onClick = { groundedCount = cnt },
                                label = { Text("$cnt") }
                            )
                        }
                    }
                    Button(
                        onClick = { onGenerateGroundedCurrentAffairs(genSubjectId, groundedTopic, groundedCount) },
                        enabled = aiState !is AiPipelineUiState.Running && groundedTopic.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_grounded_generate_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("वेब खोज से प्रश्न बनाएं ($groundedCount)")
                    }
                    if (groundedCitations.isNotEmpty()) {
                        Text("सत्यापित वेब स्रोत (${groundedCitations.size}):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            groundedCitations.forEach { cite ->
                                OutlinedButton(
                                    onClick = { runCatching { uriHandler.openUri(cite.url) } },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(cite.title.ifBlank { cite.url }, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Blueprint Comparison & Version History
        item {
            Text("परीक्षा पैटर्न ब्लूप्रिंट (${blueprints.size})", style = MaterialTheme.typography.titleMedium)
        }
        if (compareTarget != null && blueprints.size >= 2) {
            item {
                BlueprintComparisonCard(
                    oldBlueprint = activeBlueprint ?: blueprints.last(),
                    newBlueprint = compareTarget,
                    candidateBlueprints = candidateBlueprints,
                    onSelectCandidate = { compareTargetId = it.id },
                    onApproveNew = { onApproveBlueprint(compareTarget) }
                )
            }
        }
        if (blueprints.isEmpty()) {
            item {
                AdminEmptyBox("अभी कोई AI पैटर्न ब्लूप्रिंट नहीं है। पेपर विश्लेषण करने पर नया ब्लूप्रिंट यहाँ दिखेगा।")
            }
        } else {
            items(blueprints, key = { it.id }) { bp ->
                BlueprintVersionCard(bp = bp, onApprove = { onApproveBlueprint(bp) })
            }
        }

        // Section 4: AI Exam Job Queue (Progress, Failure Logs, Retry)
        if (aiExamJobs.isNotEmpty()) {
            item {
                Text("AI निष्कर्षण जॉब इतिहास (${aiExamJobs.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(aiExamJobs, key = { it.id }) { job ->
                AiExamJobCard(job = job, onRetry = { onRetryJob(job) })
            }
        }
    }
}

@Composable
fun SmallMetricChip(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun StatusPill(label: String, isSuccess: Boolean) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isSuccess) VijetaSuccessContainer else VijetaTertiaryContainer
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSuccess) VijetaSuccess else VijetaTertiary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun AdminEmptyBox(msg: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(16.dp)
    ) {
        Text(
            text = msg,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}

private fun decodeScaledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
    return runCatching {
        val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, optsBounds) }
        val maxSide = maxOf(optsBounds.outWidth, optsBounds.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val optsDecode = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, optsDecode) }
    }.getOrNull()
}

private fun resolveDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()
}
