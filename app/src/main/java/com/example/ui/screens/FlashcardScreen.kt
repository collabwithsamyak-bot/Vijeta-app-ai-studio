package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Taxonomy
import com.example.ui.theme.VijetaSuccess
import com.example.ui.theme.VijetaTertiary
import com.example.ui.viewmodel.VijetaViewModel

@Composable
fun FlashcardScreen(viewModel: VijetaViewModel) {
    var selectedSubjectId by remember { mutableStateOf("") } // empty = all subjects
    val rawCards by remember(selectedSubjectId) {
        viewModel.observeFlashcards(selectedSubjectId, "")
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val reviewMap by viewModel.flashcardReviews.collectAsStateWithLifecycle()

    FlashcardDeckContent(
        rawCards = rawCards,
        reviewMap = reviewMap,
        selectedSubjectId = selectedSubjectId,
        onSelectSubject = { selectedSubjectId = it },
        onReview = { card, mastered -> viewModel.reviewFlashcard(card, mastered) },
        initialShuffleSeed = 1
    )
}

@Composable
internal fun FlashcardDeckContent(
    rawCards: List<com.example.data.local.FlashcardEntity>,
    reviewMap: Map<String, com.example.data.remote.FlashcardReview>,
    selectedSubjectId: String,
    onSelectSubject: (String) -> Unit,
    onReview: (com.example.data.local.FlashcardEntity, Boolean) -> Unit,
    initialShuffleSeed: Int = 0
) {
    var dueOnly by remember { mutableStateOf(false) }
    var shuffleSeed by remember { mutableIntStateOf(initialShuffleSeed) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }
    var isEnglishMode by remember { mutableStateOf(false) }

    val nowMs = remember(reviewMap.size, dueOnly) { System.currentTimeMillis() }
    val cards = remember(rawCards, shuffleSeed, dueOnly, reviewMap, nowMs) {
        val filtered = if (!dueOnly) rawCards else rawCards.filter { c ->
            val safeId = c.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            val rev = reviewMap[safeId]
            rev == null || rev.reviewState == "AGAIN" || rev.nextReviewEpochMs <= nowMs
        }
        if (shuffleSeed == 0) filtered
        else filtered.shuffled(java.util.Random(shuffleSeed.toLong()))
    }

    val masteredInView = remember(rawCards, reviewMap) {
        rawCards.count { c ->
            val safeId = c.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            reviewMap[safeId]?.reviewState == "MASTERED"
        }
    }

    val safeIndex = if (cards.isEmpty()) 0 else currentIndex.coerceIn(0, cards.lastIndex)
    val currentCard = cards.getOrNull(safeIndex)

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "flashcard_flip"
    )
    val density = LocalDensity.current.density

    Column(modifier = Modifier.fillMaxSize()) {
        // Subject filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedSubjectId == "",
                onClick = {
                    onSelectSubject("")
                    currentIndex = 0
                    isFlipped = false
                },
                label = { Text("सभी विषय") },
                modifier = Modifier.testTag("flashcard_subject_all")
            )
            Taxonomy.SUBJECTS.forEach { subject ->
                FilterChip(
                    selected = selectedSubjectId == subject.id,
                    onClick = {
                        onSelectSubject(subject.id)
                        currentIndex = 0
                        isFlipped = false
                    },
                    label = { Text(subject.shortTitleHi) },
                    modifier = Modifier.testTag("flashcard_subject_${subject.id}")
                )
            }
        }

        // Due/All filter + User Card Position (no raw DB total count) + Crisp Single-Line Shuffle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (cards.isEmpty()) "प्रतीक्षा में" else "कार्ड ${safeIndex + 1}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
                FilterChip(
                    selected = dueOnly,
                    onClick = {
                        dueOnly = !dueOnly
                        currentIndex = 0
                        isFlipped = false
                    },
                    label = {
                        Text(
                            text = if (dueOnly) "केवल शेष • याद: $masteredInView" else "याद: $masteredInView",
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("flashcard_due_filter")
                )
            }

            Spacer(Modifier.width(6.dp))

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isEnglishMode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (isEnglishMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .clickable { isEnglishMode = !isEnglishMode }
                    .testTag("flashcard_lang_toggle")
            ) {
                Text(
                    text = "E|अ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isEnglishMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            Spacer(Modifier.width(6.dp))

            OutlinedButton(
                onClick = {
                    shuffleSeed++
                    currentIndex = 0
                    isFlipped = false
                },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("flashcard_shuffle_button")
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "शफ़ल करें",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (currentCard == null) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "इस विषय में अभी कोई फ्लैशकार्ड उपलब्ध नहीं है।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val safeId = currentCard.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            val reviewRecord = reviewMap[safeId]

            // 3D Flip Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (rotation <= 90f) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .graphicsLayer {
                            rotationY = rotation
                            cameraDistance = 12f * density
                        }
                        .clickable { isFlipped = !isFlipped }
                        .testTag("flashcard_surface")
                ) {
                    if (rotation <= 90f) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = Taxonomy.getSubjectTitleHi(currentCard.subjectId),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (reviewRecord != null) {
                                    Text(
                                        text = if (reviewRecord.reviewState == "MASTERED") "याद हो गया" else "दोहराना शेष",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (reviewRecord.reviewState == "MASTERED") VijetaSuccess else VijetaTertiary
                                    )
                                }
                            }

                            val cardHasEn = currentCard.frontEn.isNotBlank() || currentCard.backEn.isNotBlank()
                            val displayFront = if (isEnglishMode && currentCard.frontEn.isNotBlank()) currentCard.frontEn else currentCard.frontHi
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isEnglishMode && !cardHasEn) {
                                    Text(
                                        text = "अंग्रेज़ी उपलब्ध नहीं",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("flashcard_no_english_label")
                                    )
                                }
                                Text(
                                    text = displayFront,
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.TouchApp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "उत्तर देखने के लिए टैप करें",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        val displayBack = if (isEnglishMode && currentCard.backEn.isNotBlank()) currentCard.backEn else currentCard.backHi
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationY = 180f }
                                .padding(24.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "उत्तर / तथ्य",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = displayBack,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "दोबारा पलटने के लिए टैप करें",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Review actions + Next/Previous
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onReview(currentCard, false)
                            if (safeIndex < cards.lastIndex) {
                                currentIndex = safeIndex + 1
                                isFlipped = false
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, VijetaTertiary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = VijetaTertiary),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("flashcard_again_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("फिर से दोहराएं", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = {
                            onReview(currentCard, true)
                            if (safeIndex < cards.lastIndex) {
                                currentIndex = safeIndex + 1
                                isFlipped = false
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VijetaSuccess, contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("flashcard_mastered_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("याद हो गया", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (safeIndex > 0) {
                                currentIndex = safeIndex - 1
                                isFlipped = false
                            }
                        },
                        enabled = safeIndex > 0,
                        modifier = Modifier.testTag("flashcard_prev_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "पिछला कार्ड")
                    }
                    Text(
                        text = "दैनिक लक्ष्य: 20 कार्ड • याद: $masteredInView",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("flashcard_daily_target")
                    )
                    IconButton(
                        onClick = {
                            if (safeIndex < cards.lastIndex) {
                                currentIndex = safeIndex + 1
                                isFlipped = false
                            }
                        },
                        enabled = safeIndex < cards.lastIndex,
                        modifier = Modifier.testTag("flashcard_next_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "अगला कार्ड")
                    }
                }
            }
        }
    }
}
