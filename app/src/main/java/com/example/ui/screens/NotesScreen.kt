package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.RajasthanContext
import com.example.core.RajasthanGlossary
import com.example.core.Taxonomy
import com.example.data.local.NoteEntity
import com.example.data.local.TopicCountRow
import com.example.ui.theme.VijetaTertiary
import com.example.ui.theme.VijetaTertiaryContainer
import com.example.ui.viewmodel.VijetaViewModel
import kotlinx.coroutines.launch

@Composable
fun NotesScreen(
    viewModel: VijetaViewModel,
    initialSubjectId: String? = null,
    initialTopicHi: String? = null,
    onPracticeSubjectTopic: (subjectId: String, topicHi: String?) -> Unit = { _, _ -> },
    onOpenFlashcards: () -> Unit = {}
) {
    var selectedSubjectId by remember {
        mutableStateOf(initialSubjectId ?: Taxonomy.SUBJECTS.first().id)
    }
    var selectedTopicHi by remember { mutableStateOf(initialTopicHi.orEmpty()) }
    var selectedNote by remember { mutableStateOf<NoteEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }

    val rawFontSize by viewModel.readerFontSizeSp.collectAsStateWithLifecycle(initialValue = 17f)
    var readerFontSize by remember { mutableFloatStateOf(17f) }
    LaunchedEffect(rawFontSize) { readerFontSize = rawFontSize }

    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val savedNoteIds = remember(bookmarks) {
        bookmarks.filter { it.itemType == "NOTE" }.map { it.itemId }.toSet()
    }

    val topics: List<TopicCountRow> by remember(selectedSubjectId) {
        viewModel.observeNoteTopics(selectedSubjectId)
    }.collectAsStateWithLifecycle(initialValue = emptyList<TopicCountRow>())

    val notes: List<NoteEntity> by remember(selectedSubjectId, selectedTopicHi) {
        viewModel.observeNotes(selectedSubjectId, selectedTopicHi)
    }.collectAsStateWithLifecycle(initialValue = emptyList<NoteEntity>())

    LaunchedEffect(searchQuery) {
        if (searchQuery.trim().length >= 2) {
            searchResults = viewModel.searchNotes(searchQuery.trim())
        } else {
            searchResults = emptyList()
        }
    }

    NotesScreenContent(
        selectedSubjectId = selectedSubjectId,
        selectedTopicHi = selectedTopicHi.ifBlank { null },
        selectedNote = selectedNote,
        searchQuery = searchQuery,
        searchResults = searchResults,
        topics = topics,
        notesInTopic = notes,
        savedNoteIds = savedNoteIds,
        readerFontSizeSp = readerFontSize,
        onSelectSubject = { sid ->
            selectedSubjectId = sid
            selectedTopicHi = ""
            selectedNote = null
        },
        onSelectTopic = { topic ->
            selectedTopicHi = topic
            selectedNote = null
        },
        onSelectNote = { note -> selectedNote = note },
        onClearNote = { selectedNote = null },
        onClearTopic = { selectedTopicHi = "" },
        onSearchQueryChange = { searchQuery = it },
        onAdjustFontSize = { delta ->
            val next = (readerFontSize + delta).coerceIn(13f, 26f)
            readerFontSize = next
            viewModel.setReaderFontSizeSp(next)
        },
        onToggleBookmark = { note ->
            viewModel.toggleBookmark(
                itemType = "NOTE",
                itemId = note.id,
                subjectId = note.subjectId,
                topicHi = note.topicHi,
                titlePreview = note.titleHi
            )
        },
        onPracticeSubjectTopic = onPracticeSubjectTopic,
        onOpenFlashcards = onOpenFlashcards
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreenContent(
    selectedSubjectId: String,
    selectedTopicHi: String?,
    selectedNote: NoteEntity?,
    searchQuery: String,
    searchResults: List<NoteEntity>,
    topics: List<TopicCountRow>,
    notesInTopic: List<NoteEntity>,
    savedNoteIds: Set<String>,
    readerFontSizeSp: Float,
    onSelectSubject: (String) -> Unit,
    onSelectTopic: (String) -> Unit,
    onSelectNote: (NoteEntity) -> Unit,
    onClearNote: () -> Unit,
    onClearTopic: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAdjustFontSize: (Float) -> Unit,
    onToggleBookmark: (NoteEntity) -> Unit,
    onPracticeSubjectTopic: (subjectId: String, topicHi: String?) -> Unit,
    onOpenFlashcards: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var showGlossarySheet by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("notes_screen_root")) {
        val isWideScreen = maxWidth >= 720.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(0.42f).fillMaxHeight()) {
                    NotesListPane(
                        selectedSubjectId = selectedSubjectId,
                        onSelectSubject = onSelectSubject,
                        topics = topics.map { it.topicHi },
                        selectedTopicHi = selectedTopicHi.orEmpty(),
                        onSelectTopic = { t -> if (t.isBlank()) onClearTopic() else onSelectTopic(t) },
                        searchQuery = searchQuery,
                        onSearchQueryChange = onSearchQueryChange,
                        notes = if (searchQuery.trim().length >= 2) searchResults else notesInTopic,
                        selectedNoteId = selectedNote?.id,
                        savedNoteIds = savedNoteIds,
                        onSelectNote = onSelectNote
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outline)
                )
                Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                    val currentNote = selectedNote ?: notesInTopic.firstOrNull()
                    if (currentNote != null) {
                        NoteDetailReader(
                            note = currentNote,
                            fontSizeSp = readerFontSizeSp,
                            onIncreaseFont = { onAdjustFontSize(1.5f) },
                            onDecreaseFont = { onAdjustFontSize(-1.5f) },
                            isBookmarked = currentNote.id in savedNoteIds,
                            onToggleBookmark = { onToggleBookmark(currentNote) },
                            onOpenGlossary = { showGlossarySheet = true },
                            onPracticeTopic = {
                                onPracticeSubjectTopic(currentNote.subjectId, currentNote.topicHi)
                            },
                            onOpenFlashcards = onOpenFlashcards
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "अध्ययन के लिए बाएँ पैनल से कोई नोट्स चुनें",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            if (selectedNote != null) {
                BackHandler { onClearNote() }
                NoteDetailReader(
                    note = selectedNote,
                    fontSizeSp = readerFontSizeSp,
                    onIncreaseFont = { onAdjustFontSize(1.5f) },
                    onDecreaseFont = { onAdjustFontSize(-1.5f) },
                    isBookmarked = selectedNote.id in savedNoteIds,
                    onToggleBookmark = { onToggleBookmark(selectedNote) },
                    onOpenGlossary = { showGlossarySheet = true },
                    onPracticeTopic = {
                        onPracticeSubjectTopic(selectedNote.subjectId, selectedNote.topicHi)
                    },
                    onOpenFlashcards = onOpenFlashcards,
                    onBack = onClearNote
                )
            } else {
                NotesListPane(
                    selectedSubjectId = selectedSubjectId,
                    onSelectSubject = onSelectSubject,
                    topics = topics.map { it.topicHi },
                    selectedTopicHi = selectedTopicHi.orEmpty(),
                    onSelectTopic = { t -> if (t.isBlank()) onClearTopic() else onSelectTopic(t) },
                    searchQuery = searchQuery,
                    onSearchQueryChange = onSearchQueryChange,
                    notes = if (searchQuery.trim().length >= 2) searchResults else notesInTopic,
                    selectedNoteId = null,
                    savedNoteIds = savedNoteIds,
                    onSelectNote = onSelectNote
                )
            }
        }
    }

    if (showGlossarySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showGlossarySheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("glossary_sheet_content"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "राजस्थान GK शब्दावली (Glossary)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = {
                        coroutineScope.launch {
                            sheetState.hide()
                            showGlossarySheet = false
                        }
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "बंद करें")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(RajasthanGlossary.TERMS) { term ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = term.term,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Text(
                                            text = term.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = term.definition,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesListPane(
    selectedSubjectId: String,
    onSelectSubject: (String) -> Unit,
    topics: List<String>,
    selectedTopicHi: String,
    onSelectTopic: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    notes: List<NoteEntity>,
    selectedNoteId: String?,
    savedNoteIds: Set<String>,
    onSelectNote: (NoteEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("नोट्स व तथ्यों में खोजें (FTS)...", style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "हटाएं")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("notes_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Taxonomy.SUBJECTS.forEach { subj ->
                val selected = subj.id == selectedSubjectId
                FilterChip(
                    selected = selected,
                    onClick = { onSelectSubject(subj.id) },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface
                    ),
                    label = { Text(subj.shortTitleHi, maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("notes_subject_chip_${subj.id}")
                )
            }
        }

        if (topics.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedTopicHi.isBlank(),
                    onClick = { onSelectTopic("") },
                    shape = RoundedCornerShape(16.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    label = { Text("सभी प्रकरण", style = MaterialTheme.typography.labelSmall) }
                )
                topics.forEach { topic ->
                    val isSelected = selectedTopicHi == topic
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectTopic(if (isSelected) "" else topic) },
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        label = { Text(topic, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 4.dp))

        if (notes.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) "कोई परिणाम नहीं मिला।" else "इस विषय में नोट्स उपलब्ध नहीं हैं।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("notes_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    val isCurrent = note.id == selectedNoteId
                    val isSaved = note.id in savedNoteIds
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectNote(note) }
                            .testTag("note_card_${note.id}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = note.topicHi,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSaved) {
                                    Icon(
                                        Icons.Filled.Bookmark,
                                        contentDescription = "सहेजा गया",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = note.titleHi,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = note.contentHi.take(120),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteDetailReader(
    note: NoteEntity,
    fontSizeSp: Float,
    onIncreaseFont: () -> Unit,
    onDecreaseFont: () -> Unit,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onOpenGlossary: () -> Unit,
    onPracticeTopic: () -> Unit,
    onOpenFlashcards: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var showEnglish by remember(note.id) { mutableStateOf(false) }
    val hasEnglish = note.titleEn.isNotBlank() || note.contentEn.isNotBlank()
    val displayTitle = if (showEnglish && note.titleEn.isNotBlank()) note.titleEn else note.titleHi
    val displayContent = if (showEnglish && note.contentEn.isNotBlank()) note.contentEn else note.contentHi

    val contextBadges = remember(note.contentHi) {
        RajasthanContext.detectContextBadges(note.contentHi)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("note_detail_reader")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("note_reader_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "वापस")
                    }
                }
                Text(
                    text = Taxonomy.getSubjectTitleHi(note.subjectId),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onDecreaseFont,
                    modifier = Modifier.size(36.dp).testTag("note_font_decrease")
                ) {
                    Text("A-", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onIncreaseFont,
                    modifier = Modifier.size(36.dp).testTag("note_font_increase")
                ) {
                    Text("A+", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (showEnglish) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (showEnglish) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showEnglish = !showEnglish }
                        .testTag("note_reader_lang_toggle")
                ) {
                    Text(
                        text = "E|अ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (showEnglish) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }

                TextButton(onClick = onOpenGlossary, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text("शब्दावली", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }

                IconButton(onClick = onToggleBookmark, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = "सहेजें",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                contextBadges.forEach { badge ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = VijetaTertiaryContainer,
                        border = BorderStroke(1.dp, VijetaTertiary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = badge.text,
                            style = MaterialTheme.typography.labelSmall,
                            color = VijetaTertiary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (showEnglish && !hasEnglish) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.testTag("note_no_english_label")
                ) {
                    Text(
                        text = "अंग्रेज़ी उपलब्ध नहीं",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = displayTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "प्रकरण: ${note.topicHi}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    if (note.examSource.isNotBlank()) {
                        Text(
                            text = note.examSource,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            Text(
                text = displayContent,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.55f).sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenFlashcards,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Filled.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("फ्लैशकार्ड देखें", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onPracticeTopic,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(46.dp)
                        .testTag("note_to_practice_button")
                ) {
                    Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("इस टॉपिक के प्रश्न", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
