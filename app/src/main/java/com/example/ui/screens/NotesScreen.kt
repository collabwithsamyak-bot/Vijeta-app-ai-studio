package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Taxonomy
import com.example.data.local.NoteEntity
import com.example.ui.theme.VijetaTertiary
import com.example.ui.theme.VijetaTertiaryContainer
import com.example.ui.viewmodel.VijetaViewModel

@Composable
fun NotesScreen(viewModel: VijetaViewModel) {
    var selectedSubjectId by remember { mutableStateOf(Taxonomy.SUBJECTS.first().id) }
    var selectedTopic by remember { mutableStateOf<String?>(null) }
    var activeNote by remember { mutableStateOf<NoteEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSavedOnly by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }
    val scope = rememberCoroutineScope()

    val topics by remember(selectedSubjectId) {
        viewModel.observeNoteTopics(selectedSubjectId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val notesInTopic by remember(selectedSubjectId, selectedTopic) {
        viewModel.observeNotes(selectedSubjectId, selectedTopic.orEmpty())
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val savedNoteIds = remember(bookmarks) {
        bookmarks.filter { it.itemType == "NOTE" }.map { it.itemId }.toSet()
    }
    val fontSizeSp by viewModel.readerFontSizeSp.collectAsStateWithLifecycle()

    LaunchedEffect(searchQuery) {
        searchResults = if (searchQuery.trim().length >= 2) {
            viewModel.searchNotes(searchQuery)
        } else {
            emptyList()
        }
    }

    if (activeNote != null) {
        BackHandler { activeNote = null }
        val note = activeNote!!
        val isSaved = note.id in savedNoteIds
        NoteReaderScreen(
            note = note,
            fontSizeSp = fontSizeSp,
            isBookmarked = isSaved,
            onDecreaseFont = { viewModel.adjustReaderFontSize(-1.5f) },
            onIncreaseFont = { viewModel.adjustReaderFontSize(1.5f) },
            onToggleBookmark = {
                viewModel.toggleBookmark("NOTE", note.id, note.subjectId, note.topicHi, note.titleHi)
            },
            onBack = { activeNote = null }
        )
        return
    }

    if (selectedTopic != null) {
        BackHandler { selectedTopic = null }
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedTopic = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "वापस")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedTopic!!, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${Taxonomy.getSubjectTitleHi(selectedSubjectId)} • ${notesInTopic.size} नोट्स",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notesInTopic, key = { it.id }) { note ->
                    NoteSummaryCard(
                        note = note,
                        isSaved = note.id in savedNoteIds,
                        onClick = { activeNote = note }
                    )
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search & Saved toggle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("नोट्स में खोजें (जैसे कालीबंगा, अरावली, 1857)...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "साफ करें")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("notes_search_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showSavedOnly,
                    onClick = { showSavedOnly = false },
                    label = { Text("विषयवार नोट्स") }
                )
                FilterChip(
                    selected = showSavedOnly,
                    onClick = { showSavedOnly = true },
                    leadingIcon = {
                        Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("सहेजे गए (${savedNoteIds.size})") }
                )
            }
        }

        if (searchQuery.trim().length >= 2) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(searchResults, key = { it.id }) { note ->
                    NoteSummaryCard(
                        note = note,
                        isSaved = note.id in savedNoteIds,
                        onClick = { activeNote = note }
                    )
                }
            }
        } else if (showSavedOnly) {
            val savedRecords = bookmarks.filter { it.itemType == "NOTE" }
            if (savedRecords.isEmpty()) {
                BoxEmptyMessage("अभी कोई नोट बुकमार्क नहीं किया गया है।")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(savedRecords, key = { it.id }) { bm ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    scope.launch {
                                        viewModel.getNoteById(bm.itemId)?.let { activeNote = it }
                                    }
                                }
                                .testTag("saved_note_card_${bm.itemId}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(bm.titlePreview, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${Taxonomy.getSubjectTitleHi(bm.subjectId)} • ${bm.topicHi}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Horizontal Subject Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Taxonomy.SUBJECTS.forEach { subject ->
                    FilterChip(
                        selected = selectedSubjectId == subject.id,
                        onClick = { selectedSubjectId = subject.id },
                        label = { Text(subject.shortTitleHi) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(topics, key = { it.topicHi }) { topic ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedTopic = topic.topicHi }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(topic.topicHi, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${topic.totalCount} नोट्स",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteSummaryCard(
    note: NoteEntity,
    isSaved: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = note.titleHi,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (isSaved) {
                    Icon(
                        Icons.Filled.Bookmark,
                        contentDescription = "सहेजा गया",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (note.isAutoAddedFromExam) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = VijetaTertiaryContainer
                ) {
                    Text(
                        text = "नया परीक्षा तथ्य",
                        style = MaterialTheme.typography.labelSmall,
                        color = VijetaTertiary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = note.contentHi,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun NoteReaderScreen(
    note: NoteEntity,
    fontSizeSp: Float,
    isBookmarked: Boolean,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    onToggleBookmark: () -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "वापस")
                    }
                    Text("नोट्स रीडर", style = MaterialTheme.typography.titleMedium)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDecreaseFont, modifier = Modifier.testTag("font_decrease_button")) {
                        Text("A-", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onIncreaseFont, modifier = Modifier.testTag("font_increase_button")) {
                        Text("A+", fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onToggleBookmark, modifier = Modifier.testTag("note_bookmark_button")) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "बुकमार्क",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = Taxonomy.getSubjectTitleHi(note.subjectId),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (note.isAutoAddedFromExam) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = VijetaTertiaryContainer
                    ) {
                        Text(
                            text = "नया परीक्षा तथ्य",
                            style = MaterialTheme.typography.labelSmall,
                            color = VijetaTertiary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = note.titleHi,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (note.examSource.isNotBlank()) {
                Text(
                    text = "स्रोत परीक्षा: ${note.examSource}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text(
                text = note.contentHi,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.62f).sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BoxEmptyMessage(msg: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
