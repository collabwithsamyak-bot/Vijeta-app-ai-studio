package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.core.ensureFirebaseInitialized
import com.example.data.local.McqEntity
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.QuizAttempt
import com.example.ui.theme.VijetaTheme
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Vijeta", appName)
  }

  @Test
  fun `uninitialized Firebase falls back cleanly to offline demo mode without crashing`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirebaseApp.getApps(context).toList().forEach { app ->
      try {
        app.delete()
      } catch (_: Exception) {
      }
    }

    val repo = FirestoreRepository(db = null, auth = null)
    assertFalse(repo.isFirebaseAvailable)
    assertEquals("विजेता अभ्यर्थी (ऑफ़लाइन डेमो)", repo.observeUserProfile("offline_demo_user").first()?.displayName)

    val startRes = repo.startQuizAttempt("itihas", "मेवाड़", 0, "SET", listOf("q1"), 60)
    assertTrue(startRes.isSuccess)
    val submitRes = repo.submitQuizAttempt(
      attempt = QuizAttempt(id = startRes.getOrThrow(), durationSeconds = 60L),
      mcqs = listOf(McqEntity("q1", "प्रश्न?", "अ", "ब", "स", "द", 1, "व्याख्या", "itihas", "मेवाड़")),
      answers = mapOf("q1" to 1),
      markedIds = emptyList(),
      remainingSeconds = 40
    )
    assertTrue(submitRes.isSuccess)
    assertEquals(1L, submitRes.getOrThrow().correctCount)

    if (!ensureFirebaseInitialized(context)) {
      composeRule.setContent {
        VijetaTheme {
          VijetaRoot()
        }
      }
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("offline_demo_banner").assertIsDisplayed()
    }
  }
}
