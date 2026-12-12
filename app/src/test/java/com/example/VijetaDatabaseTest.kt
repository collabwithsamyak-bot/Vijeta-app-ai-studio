package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.TargetExamProfile
import com.example.core.Taxonomy
import com.example.data.local.BookmarkEntity
import com.example.data.local.ContentRepository
import com.example.data.local.McqEntity
import com.example.data.local.NoteEntity
import com.example.data.local.VijetaDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VijetaDatabaseTest {

    private lateinit var context: Context
    private lateinit var db: VijetaDatabase
    private lateinit var contentRepo: ContentRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VijetaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        contentRepo = ContentRepository(context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun fts4SearchNotesAndMcqsWorksWithLikeFallback() = runTest {
        db.noteDao().upsertAll(
            listOf(
                NoteEntity(
                    id = "n1",
                    titleHi = "कालीबंगा सभ्यता",
                    contentHi = "कालीबंगा हनुमानगढ़ जिले में घग्घर नदी के किनारे स्थित प्रमुख सिंधु घाटी स्थल है।",
                    subjectId = "itihas",
                    topicHi = "प्राचीन सभ्यताएँ"
                ),
                NoteEntity(
                    id = "n2",
                    titleHi = "चम्बल नदी परियोजना",
                    contentHi = "चम्बल नदी पर गांधी सागर, राणा प्रताप सागर व जवाहर सागर बांध स्थित हैं।",
                    subjectId = "bhugol",
                    topicHi = "अपवाह तंत्र"
                )
            )
        )
        db.mcqDao().upsertAll(
            listOf(
                McqEntity(
                    id = "q1",
                    questionHi = "कालीबंगा सभ्यता की खोज किसने की?",
                    option0Hi = "अमलानंद घोष",
                    option1Hi = "दयाराम साहनी",
                    option2Hi = "रतनचंद्र अग्रवाल",
                    option3Hi = "बी. बी. लाल",
                    correctIndex = 0,
                    explanationHi = "1952 में अमलानंद घोष ने कालीबंगा की खोज की।",
                    subjectId = "itihas",
                    topicHi = "प्राचीन सभ्यताएँ"
                )
            )
        )

        val noteHits = contentRepo.searchNotes("कालीबंगा")
        assertTrue(noteHits.any { it.id == "n1" })

        val mcqHits = contentRepo.searchPracticeMcqs("कालीबंगा")
        assertTrue(mcqHits.any { it.id == "q1" })
    }

    @Test
    fun generateWeightedMockMcqsRespectsCountAndDistribution() = runTest {
        val sampleMcqs = Taxonomy.SUBJECTS.flatMapIndexed { sIdx, subj ->
            (1..10).map { idx ->
                McqEntity(
                    id = "mock_${subj.id}_$idx",
                    questionHi = "${subj.shortTitleHi} प्रश्न $idx?",
                    option0Hi = "विकल्प A",
                    option1Hi = "विकल्प B",
                    option2Hi = "विकल्प C",
                    option3Hi = "विकल्प D",
                    correctIndex = 0,
                    explanationHi = "व्याख्या $sIdx-$idx",
                    subjectId = subj.id,
                    topicHi = "मिश्रित"
                )
            }
        }
        db.mcqDao().upsertAll(sampleMcqs)

        val mockMcqs = contentRepo.generateWeightedMockMcqs(
            profile = TargetExamProfile.RPSC_RAS,
            totalQuestions = 20
        )
        assertEquals(20, mockMcqs.size)
        assertEquals(20, mockMcqs.map { it.id }.distinct().size)
        assertTrue(mockMcqs.map { it.subjectId }.distinct().size >= 5)
    }

    @Test
    fun migration5To6AddsBookmarkFolderAndFtsTablesCleanly() = runTest {
        val dbName = "test_mig_5_6_${System.currentTimeMillis()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `notes` (`id` TEXT NOT NULL, `titleHi` TEXT NOT NULL, `contentHi` TEXT NOT NULL, `titleEn` TEXT NOT NULL, `contentEn` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `topicHi` TEXT NOT NULL, `isCurrentAffairs` INTEGER NOT NULL, `isAutoAddedFromExam` INTEGER NOT NULL, `examSource` TEXT NOT NULL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `mcqs` (`id` TEXT NOT NULL, `questionHi` TEXT NOT NULL, `option0Hi` TEXT NOT NULL, `option1Hi` TEXT NOT NULL, `option2Hi` TEXT NOT NULL, `option3Hi` TEXT NOT NULL, `correctIndex` INTEGER NOT NULL, `explanationHi` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `topicHi` TEXT NOT NULL, `questionEn` TEXT NOT NULL, `explanationEn` TEXT NOT NULL, `source` TEXT NOT NULL, `isAiGenerated` INTEGER NOT NULL, `isCurrentAffairs` INTEGER NOT NULL, `examSource` TEXT NOT NULL, `difficulty` TEXT NOT NULL, `blueprintId` TEXT NOT NULL, `stemHash` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `option0En` TEXT NOT NULL, `option1En` TEXT NOT NULL, `option2En` TEXT NOT NULL, `option3En` TEXT NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `bookmarks` (`id` TEXT NOT NULL PRIMARY KEY, `remoteDocId` TEXT NOT NULL, `userId` TEXT NOT NULL, `itemType` TEXT NOT NULL, `itemId` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `topicHi` TEXT NOT NULL, `titlePreview` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL)")
                    db.execSQL("INSERT INTO notes VALUES ('n_mig','मेवाड़ इतिहास','महाराणा कुम्भा स्थापत्य कला','','','itihas','मेवाड़',0,0,'','seed',1)")
                    db.execSQL("INSERT INTO bookmarks VALUES ('u__MCQ_1','MCQ_1','u','MCQ','q1','itihas','मेवाड़','प्रश्न',1,0,'SYNCED')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val rawDb = helper.writableDatabase
        VijetaDatabase.MIGRATION_5_6.migrate(rawDb)

        rawDb.query("SELECT folderName FROM bookmarks WHERE id = 'u__MCQ_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("रिवीजन", c.getString(0))
        }
        rawDb.query("SELECT titleHi FROM notes_fts WHERE notes_fts MATCH 'मेवाड़*'").use { c ->
            assertTrue(c.moveToFirst())
        }
        rawDb.close()
        context.deleteDatabase(dbName)
    }
}
