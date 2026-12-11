package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.Taxonomy
import com.example.data.local.FlashcardEntity
import com.example.data.local.ImportType
import com.example.data.local.McqEntity
import com.example.data.local.NoteEntity
import com.example.data.local.SubjectInventory
import com.example.ui.theme.VijetaError

private data class BrowserRowItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val subjectId: String
)

@Composable
internal fun AdminDataManagementTab(
    totalNotes: Int,
    totalCards: Int,
    totalMcqs: Int,
    pyqCount: Int,
    aiMcqCount: Int,
    inventories: List<SubjectInventory>,
    browserType: ImportType,
    browserSubjectId: String?,
    browserQuery: String,
    browserNotes: List<NoteEntity>,
    browserFlashcards: List<FlashcardEntity>,
    browserMcqs: List<McqEntity>,
    selectedIds: Set<String>,
    onSelectBrowserType: (ImportType) -> Unit,
    onSelectBrowserSubject: (String?) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleSelectId: (String) -> Unit,
    onSelectAllVisible: (List<String>) -> Unit,
    onClearCollection: (ImportType, String?) -> Unit,
    onDeleteSelectedRecords: (ImportType, Set<String>) -> Unit,
    onLaunchReplaceCollection: () -> Unit
) {
    var confirmClearTarget by remember { mutableStateOf<Pair<ImportType, String?>?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    val rows = remember(browserType, browserNotes, browserFlashcards, browserMcqs) {
        when (browserType) {
            ImportType.NOTES -> browserNotes.map {
                BrowserRowItem(it.id, it.titleHi, "${Taxonomy.getSubjectTitleHi(it.subjectId)} • ${it.topicHi}", it.subjectId)
            }
            ImportType.FLASHCARDS -> browserFlashcards.map {
                BrowserRowItem(it.id, it.frontHi, "${Taxonomy.getSubjectTitleHi(it.subjectId)} • ${it.backHi.take(60)}", it.subjectId)
            }
            ImportType.MCQS -> browserMcqs.map {
                BrowserRowItem(it.id, it.questionHi, "${Taxonomy.getSubjectTitleHi(it.subjectId)} • ${it.topicHi}", it.subjectId)
            }
        }
    }
    val visibleIds = remember(rows) { rows.map { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("data_management_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Server Inventory Summary
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("सर्वर इन्वेंटरी (सभी संग्रहों का लाइव विवरण)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "नोट्स: $totalNotes • फ्लैशकार्ड: $totalCards • कुल MCQ: $totalMcqs (PYQ: $pyqCount, AI: $aiMcqCount)",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    inventories.forEach { sub ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(sub.shortTitleHi, style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = "नोट्स ${sub.notesCount} | कार्ड ${sub.flashcardsCount} | MCQ ${sub.mcqsCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Collection Actions: Clear & Replace
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("संग्रह प्रबंधन (Clear / Replace / Delete)", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ImportType.entries.forEach { t ->
                            FilterChip(
                                selected = browserType == t,
                                onClick = { onSelectBrowserType(t) },
                                label = { Text(t.labelHi) },
                                modifier = Modifier.testTag("manage_type_${t.name}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = browserSubjectId == null,
                            onClick = { onSelectBrowserSubject(null) },
                            label = { Text("सभी विषय") },
                            modifier = Modifier.testTag("manage_subject_ALL")
                        )
                        Taxonomy.SUBJECTS.forEach { s ->
                            FilterChip(
                                selected = browserSubjectId == s.id,
                                onClick = { onSelectBrowserSubject(s.id) },
                                label = { Text(s.shortTitleHi) },
                                modifier = Modifier.testTag("manage_subject_${s.id}")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { confirmClearTarget = browserType to browserSubjectId },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VijetaError),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("clear_collection_button")
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear Collection", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = onLaunchReplaceCollection,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("replace_collection_button")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Replace Collection", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Search & Multi-select Toolbar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = browserQuery,
                    onValueChange = onQueryChange,
                    label = { Text("रिकॉर्ड खोजें (शीर्षक / प्रश्न / टॉपिक)") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (browserQuery.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "साफ करें")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("record_browser_search")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { onSelectAllVisible(visibleIds) },
                        enabled = rows.isNotEmpty(),
                        modifier = Modifier.testTag("select_all_records_button")
                    ) {
                        val allSelected = rows.isNotEmpty() && selectedIds.size == visibleIds.size
                        Text(if (allSelected) "सभी अचयनित करें" else "सभी दृश्यमान चुनें (${rows.size})")
                    }

                    Button(
                        onClick = { confirmDeleteSelected = true },
                        enabled = selectedIds.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = VijetaError),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("delete_selected_records_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("चयनित हटाएं (${selectedIds.size})")
                    }
                }
            }
        }

        if (rows.isEmpty()) {
            item {
                AdminEmptyBox("इस फ़िल्टर में कोई रिकॉर्ड उपलब्ध नहीं है।")
            }
        } else {
            items(rows, key = { it.id }) { row ->
                val isSelected = row.id in selectedIds
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleSelectId(row.id) }
                        .testTag("record_row_${row.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelectId(row.id) }
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = row.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClearTarget != null) {
        val (type, subId) = confirmClearTarget!!
        val label = if (subId == null) "सभी विषयों" else Taxonomy.getSubjectTitleHi(subId)
        AlertDialog(
            onDismissRequest = { confirmClearTarget = null },
            title = { Text("संग्रह हटाएं (Clear Collection)?") },
            text = { Text("क्या आप $label के सभी ${type.labelHi} हटाना चाहते हैं? यह क्रिया डेटाबेस लेन-देन और ऑडिट लॉग के साथ निष्पादित होगी।") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearCollection(type, subId)
                        confirmClearTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VijetaError),
                    modifier = Modifier.testTag("confirm_clear_collection_dialog_button")
                ) {
                    Text("हाँ, साफ करें")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearTarget = null }) { Text("रद्द करें") }
            }
        )
    }

    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("${selectedIds.size} चयनित रिकॉर्ड हटाएं?") },
            text = { Text("क्या आप चुने गए ${selectedIds.size} ${browserType.labelHi} स्थायी रूप से हटाना चाहते हैं? यह क्रिया ऑडिट लॉग में दर्ज होगी।") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSelectedRecords(browserType, selectedIds)
                        confirmDeleteSelected = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VijetaError),
                    modifier = Modifier.testTag("confirm_delete_selected_dialog_button")
                ) {
                    Text("हाँ, हटाएं")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) { Text("रद्द करें") }
            }
        )
    }
}
