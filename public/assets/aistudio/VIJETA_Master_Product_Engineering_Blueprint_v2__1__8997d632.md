# VIJETA --- Product Requirements & Technical Blueprint

**Document type:** Product Requirements Document (PRD) + preliminary
technical blueprint\
**Version:** 2.0 (consolidated master specification)\
**Status:** Consolidated product + engineering specification; repository audit and implementation gates remain to be executed\
**Product:** VIJETA\
**Primary platform:** Android\
**Primary audience:** Students preparing for Rajasthan competitive
examinations\
**Primary content domain:** Rajasthan General Knowledge (Rajasthan GK)\
**Primary language:** Hindi\
**Revenue model:** Free, ad-supported application using Google AdMob

------------------------------------------------------------------------

## 0. Consolidation Rules and Conflict Resolution (Authoritative)

This v2 document consolidates the product-discovery decisions and the later engineering brief. Where older prompts conflict, the rules below are authoritative. The technical requirements are implementation targets, not proof that the current repository already contains them.

| Topic | Final decision |
|---|---|
| Product scope | Rajasthan GK only; one shared question pool across Rajasthan exams; Chapter → Topic taxonomy. |
| Student AI | No student chatbot, AI doubt solver, AI answer generation or AI-explanation reward. AI is Admin-side only. |
| PYQ | Admin uploads PYQ papers for internal pattern analysis; no student-facing PYQ section. |
| Theme | System-following Light/Dark with minimal blue identity; do not force dark-first. |
| Offline | Server-first, online-first hybrid. Recent content and on-demand downloaded packs are cached in Room; downloaded content can work offline. No full-catalogue bulk download by default. |
| Flashcards | Admin-approved, random selection, card flip, self-rating and 20/day. SM-2 is deferred, not part of launch. |
| Marking | Default +2 / −2/3 / 0; student may configure marks in Settings; snapshot the scheme per attempt. |
| Ads | AdMob primary. Anchored banners on Home/Practice only; no ads during tests, Notes, Flashcards or Admin. Interstitials only at natural breaks with cooldown. Rewarded ads may grant extra practice/mock tests, never AI explanations. |
| Onboarding | Product-first welcome before Google login; compact goal/exam setup; optional goal naming; truthful real sync; no compulsory tutorial or forced profile completion. |
| Content | Launch target ~10,000 reviewed questions. Legacy seed data may be migrated once, then removed from APK assets after successful server verification. |
| Backend | FastAPI + Firebase/Firestore + Cloudflare R2 + modern `google-genai` for Admin-only generation, subject to repository audit and credentials/cost validation. |
| Room migration | If repository is currently at Room v4, migrate to v5 with Double/REAL score precision and lossless migration. Confirm actual schema before applying. |

### 0.1 Explicitly rejected conflicting instructions

- Do not add student-facing AI explanations or a rewarded-ad AI explanation quota.
- Do not replace the agreed System theme with mandatory Dark-First mode.
- Do not introduce SM-2 as the default flashcard scheduler; random selection remains the launch behaviour.
- Do not bulk-download all study content at first launch. Sync the manifest and a small starter set, then download/cache additional packs on demand.
- Do not expose PYQ papers as a student module.
- Do not treat the proposed file paths, Room version, seed counts, endpoint behaviour or existing implementation as verified until source inspection confirms them.

------------------------------------------------------------------------

## 1. Executive Summary

VIJETA is a Hindi-first Rajasthan GK preparation app for students
preparing for RPSC and RSSB/Rajasthan recruitment examinations. It
provides a shared Rajasthan GK question bank, chapter/topic practice,
daily quizzes, mock tests, notes, flashcards, mistake-based revision,
progress analytics and an optional leaderboard.

The question bank is shared across the supported Rajasthan examinations.
Selecting exams helps personalize priorities and recommendations; it
must not restrict students to separate exam-specific question banks.

The app is online-first with hybrid resilience. The APK contains no study-material seed JSON. Approved content is served from the backend/CDN and cached in Room. Recently used content and explicitly downloaded subject/chapter packs remain available offline; the app does not bulk-download the entire catalogue by default. Active tests and answers must survive network loss and app restart.

AI is an **admin-side content-production and research tool only**.
Students must not receive an AI chatbot, AI doubt solver, AI-generated
live answers or direct access to AI APIs. Admins upload authorized
source materials and previous-year papers. The AI analyses exam
patterns, generates similar-style learning content from the supplied
study material, performs quality checks and places results in a review
queue. Content becomes public only after an authorized Admin approval.

The launch target is approximately **10,000 reviewed questions**,
growing gradually while avoiding repetitive or near-duplicate questions.

------------------------------------------------------------------------

## 2. Product Vision and Principles

### 2.1 Vision

Make Rajasthan GK preparation more organized, measurable and accessible
through a clean, reliable and affordable mobile learning experience.

### 2.2 Product principles

1.  **Rajasthan GK only:** Do not expand into general all-subject
    competitive-exam preparation unless the product owner explicitly
    changes scope.
2.  **Hindi-first:** Hindi is the default language, with an English
    interface/content option.
3.  **Shared question bank:** One Rajasthan GK content pool serves all
    supported exams.
4.  **Admin-controlled AI:** AI assists content creation and
    verification; humans approve publication.
5.  **No student AI:** No student-facing chatbot, doubt solver or AI API
    usage.
6.  **Exam relevance:** Topic priority and question selection should
    reflect verified previous-year exam frequency and importance.
7.  **Non-repetitive practice:** Avoid exact and semantically similar
    duplicate questions.
8.  **Simple, premium UI:** Functionality comparable to established
    exam-preparation apps, presented with a cleaner and less cluttered
    interface.
9.  **Budget-conscious engineering:** Avoid unnecessary paid AI calls,
    excessive background requests and expensive student-side services.
10. **Reliable tests:** Test attempts, timers, scoring and recovery must
    be dependable and auditable.
11. **Privacy by default:** Personal information is not exposed on
    public profiles or leaderboards.
12. **No referral rewards:** Referral is an invitation/sharing feature,
    not a rewards programme.

------------------------------------------------------------------------

## 3. Target Exams and Users

### 3.1 Supported examination audiences

-   RPSC RAS
-   RSSB CET
-   Patwar
-   REET
-   Grade 3 Teacher
-   Rajasthan Police
-   RPSC 1st Grade
-   Other Rajasthan competitive examinations, where Rajasthan GK is
    relevant

The exam list should be manageable by Admin so additional Rajasthan
examinations can be added without restructuring the question bank.

### 3.2 Student levels

The app should support beginners, intermediate learners and advanced
candidates.

### 3.3 Exam selection

-   Students can select multiple exams during onboarding.
-   Profile completion can be deferred after Google login.
-   Exam selection is used for personalization, topic priority and
    relevant recommendations.
-   Exam selection must not filter out questions from the shared
    Rajasthan GK pool by default.

------------------------------------------------------------------------

## 4. Scope

### 4.1 In scope for the product

-   Google sign-in
-   Student profile and settings
-   Home dashboard
-   Rajasthan GK chapter/topic catalogue
-   Daily quiz
-   Topic practice
-   Mock tests
-   Custom tests
-   Notes and study material
-   Flashcards
-   Bookmarks
-   Mistake Book
-   Test history and result analysis
-   Progress dashboard
-   Optional leaderboard
-   Notifications and reminders
-   Global search
-   AdMob monetization
-   Referral sharing without rewards
-   Admin web dashboard and Admin Android access
-   Admin-side AI content generation and PYQ pattern analysis
-   Source tracking and review workflow
-   Content publishing and scheduling
-   Analytics for product and content operations

### 4.2 Explicitly out of scope

-   Student-facing AI chatbot or doubt solver
-   Student access to Gemini or another AI API
-   Separate student-facing PYQ section
-   Separate exam-specific question banks
-   Bulk download of the entire content catalogue by default (on-demand approved packs and recent-content caching are supported)
-   Referral cash, points, free tests or other rewards
-   XP points or reward-based gamification
-   Student-facing source citations for every question
-   Unapproved AI-generated content being published automatically

### 4.3 PYQ policy

Previous-year question papers are an **Admin-side analysis input**, not
a separate student module.

Admin uploads original/authorized PYQ papers. The AI extracts and
analyses patterns such as: - Topics and subtopics asked - Question
formats and styles - Difficulty - Repeated concepts and emphasis -
Assertion--Reason and True/False patterns - Exam-specific trends and
frequency

The AI then uses Admin-provided authorized study materials to generate
new questions in comparable formats and styles. It must not simply
reproduce copyrighted papers or protected material beyond what is
legally permitted. Admin reviews and approves generated content before
publication.

------------------------------------------------------------------------

## 5. Supported Languages and Content Policy

### 5.1 Default language

-   Hindi is the default language.
-   English can be selected through a one-tap language toggle.
-   The interface should support both Hindi and English.
-   Use proper Unicode Devanagari rendering, including matras, conjuncts
    and punctuation.

### 5.2 English content

The selected preference is automatic translation. Preserve the original
Hindi content and translation linkage. Use terminology consistency
checks and flag uncertain or important factual translations for Admin
review before publication. Avoid literal translations that distort
Rajasthan-specific names or exam terminology.

### 5.3 Typography and reading

-   Adjustable font size.
-   Respect Android system font/display scaling.
-   Normal and Comfortable Reading modes for notes.
-   Use a high-quality Devanagari typeface with broad glyph coverage;
    select the exact font after device and licensing validation.
-   English typeface should pair well with the Hindi typeface.

------------------------------------------------------------------------

## 6. Information Architecture and Navigation

### 6.1 Bottom navigation

Three primary tabs:

1.  **Home**
2.  **Practice**
3.  **Progress**

### 6.2 More/Menu items

-   Flashcards
-   Mistake Book
-   Bookmarks
-   Test History
-   Refer VIJETA
-   Settings
-   Weekly Reports
-   Monthly Reports
-   Help & Support

### 6.3 Global search

Search should be available globally across: - Questions - Chapters -
Topics - Notes

Search behaviour: - Recent search history enabled. - Suggestions based
on recent student activity. - Filters: Chapter, Topic and Difficulty. -
Group results by content type. - When no result is found, suggest
related topics and spelling alternatives. - Search Hindi and English
keywords.

------------------------------------------------------------------------

## 7. Home Dashboard

The Home screen should be compact and personalized, with the following
components:

1.  Greeting such as "नमस्ते" / "Good Morning".
2.  Prominent Daily Target progress card with a circular indicator.
3.  Continue Learning card showing the last studied chapter/topic.
4.  Compact study streak indicator.
5.  Weak-topic recommendations based on student performance.
6.  Quick Practice shortcuts:
    -   Daily Quiz
    -   Topic Practice
    -   Flashcards
    -   Mistake Book
7.  Important Admin announcements.

Mock Test and Custom Test remain available in the Practice section.

The dashboard should not become crowded. Secondary statistics belong in
Progress.

------------------------------------------------------------------------

## 8. Content Taxonomy and Question Bank

### 8.1 Structure

Use the simplified hierarchy:

**Chapter → Topic → Content**

Do not add a separate subject layer unless a future approved requirement
needs it.

### 8.2 Launch content target

-   Initial launch target: approximately 10,000 reviewed questions.
-   Expand gradually based on coverage gaps and quality.
-   Avoid generating large quantities merely to reach a number.
-   Ensure broad chapter/topic coverage before overfilling a few popular
    topics.

### 8.3 Question data requirements

Each question should support, as applicable:

-   Stable question ID
-   Question text in Hindi
-   English translation, if available
-   Four answer choices: A, B, C and D
-   Fifth selectable option E: **Not Attempted**
-   Verified correct answer (A--D)
-   Detailed Hindi explanation
-   English explanation, if available
-   Difficulty: Easy / Medium / Hard
-   Chapter and topic IDs
-   Exam relevance and frequency metadata
-   Important facts / extra knowledge
-   Optional image or diagram
-   Content status and version
-   Source book/document, chapter and page
-   Admin-only reference/source URLs
-   Created/reviewed/published timestamps
-   Duplicate-detection fingerprints
-   Factual verification status

Source references are visible in the Admin panel only, not to students.

### 8.4 Content types

-   MCQs
-   Detailed question explanations
-   Short revision notes
-   Important facts / one-liners
-   Comparison tables
-   Mind maps
-   Maps, images and diagrams
-   Historical timelines
-   Flashcards
-   Topic-wise revision tests
-   Assertion--Reason questions
-   True/False questions

### 8.5 Question quality

Quality controls must include: - Correct-answer verification -
Explanation correctness - Factual consistency - Duplicate detection -
Semantic near-duplicate detection - Difficulty classification -
Chapter/topic tagging - Language quality - Source traceability

Strict duplicate policy: block exact and semantically similar duplicates
from publication unless a reviewer explicitly resolves a legitimate
distinction.

If the answer cannot be verified from reliable sources, generate an
alternative question rather than publishing an uncertain one.

### 8.6 Question selection

Practice selection should combine: - Exam-frequency weighting - Topic
importance - Randomization - Student weak-topic information where
relevant - Difficulty constraints chosen by the student in Custom Test

Topics frequently represented in relevant exams should receive higher
selection priority. Selection should remain varied to reduce repetition.

------------------------------------------------------------------------

## 9. Student Onboarding, Login and Profile

### 9.1 Onboarding

1. Product-first VIJETA welcome screen appears before the sign-in wall, with a real-looking quiz/score preview and concise Hindi value proposition.
2. Primary CTA: ‘तैयारी शुरू करें’; secondary Google sign-in/login action remains clear.
3. Google login is required before student data is saved or study progress is synchronized.
4. After login, use a compact setup flow: choose multiple target exams and a daily target (15/25/50/100; default 25). The progress indicator may begin at 20% to reduce perceived friction, but must not imply completed work.
5. Offer an optional personal focus-goal/playlist name with a prefilled suggestion; allow one-tap skip. Do not force profile completion or a long 10-screen questionnaire.
6. Start the real manifest/starter-content sync only when connected; show truthful stage/progress states and never fake loading.
7. Land on Home with one recommended ‘आज का एक कार्य’ card based on available content and selected goals.
8. Celebrate the first completed drill with subtle feedback. Ask about reminders or feedback only after a meaningful completed session, never on first launch.
9. Notification permission is requested contextually when the student enables reminders.
10. No compulsory tutorial; coach marks are optional, dismissible and shown only when a feature first appears.

### 9.2 Login

-   Google sign-in only.
-   Account verification is optional where supported by the
    authentication flow.
-   Recovery should support Google account recovery and mobile recovery.
-   One active device per account.
-   When a new device logs in, revoke the previous active session.

### 9.3 Profile fields

-   Name
-   Profile photo
-   Selected exams
-   State
-   Date of birth

### 9.4 Privacy

-   Mobile number visible only to Admin.
-   Public profile shows name, profile photo and leaderboard rank only.
-   Email, phone, DOB and other personal details remain private.
-   Leaderboard participation is optional.

------------------------------------------------------------------------

## 10. Student Settings

Settings should include:

-   Hindi / English language
-   System theme
-   Adjustable font size
-   Normal / Comfortable notes reading mode
-   Daily question target
-   Positive marks and negative deduction
-   Notification preferences
-   Leaderboard participation
-   Account and device/session controls
-   Privacy and account deletion
-   Help and Support

### 10.1 Theme

The default theme follows Android system appearance (Light/Dark/System setting). The visual system uses a minimal layout, blue primary colour, rounded cards and buttons, subtle animations, adjustable readable Devanagari typography and a consistent light/dark slate-blue surface family. Do not force dark-first mode; users may follow System or explicitly choose Light/Dark if the final settings implementation supports all three.

### 10.2 Marking scheme

Default: - Correct: +2 - Incorrect: −2/3 - Unattempted: 0

Students can change positive marks and negative deduction in Settings.
The selected marking scheme must be stored with each test attempt so
historical results remain reproducible even if settings change later.

------------------------------------------------------------------------

## 11. Practice and Test Engine

### 11.1 Test types

-   Daily Quiz
-   Topic Practice
-   Mock Test
-   Custom Test

No separate PYQ section.

### 11.2 Test configuration

  Test type                 Questions                         Duration
  ---------------- ------------------ --------------------------------
  Daily Quiz                       10                       15 minutes
  Topic Practice                   10                       15 minutes
  Mock Test                        50                       60 minutes
  Custom Test        Student-selected   Based on configured test rules

Mock tests use a common Rajasthan GK pattern, not a separate mock paper
for each exam.

### 11.3 Custom Test

Student can select: - Topic - Difficulty - Number of questions

Custom Test should be available to every student.

### 11.4 Test selection

-   Random + exam-frequency weighted question selection.
-   Topic distribution weighted by exam importance.
-   Difficulty based on Admin/PYQ analysis and refined by aggregated
    student response statistics.
-   Do not infer difficulty from a tiny sample. Use a minimum attempt
    threshold before recalculating.
-   High correct-response rate may indicate easier questions; low
    correct-response rate may indicate harder questions, but sample size
    and question quality must be considered.

### 11.5 Question screen

-   One question per screen.
-   Navigation palette available.
-   Free navigation: students can visit any question at any time.
-   Shuffle question order, answer options and topic sequence where
    appropriate.
-   Inline images/diagrams; no image zoom requirement.
-   Adjustable font size.
-   Actions: Bookmark, Clear, Mark for Review and Report.

### 11.6 Five-option behaviour

Every MCQ has: - A, B, C, D: answer choices - E: Not Attempted

E is an actual selectable option. Selecting E records the question as
Not Attempted and awards zero marks. If no option is selected, the
question remains Unanswered. Clear Answer and selecting E are distinct
actions.

### 11.7 Question palette statuses

-   Answered
-   Unanswered
-   Marked for Review
-   Not Attempted (E selected)
-   Not Visited

A question may be both answered and marked for review; the palette must
communicate review status clearly.

### 11.8 Submission confirmation

Before final submission, show: - Attempted count - Unanswered count -
Not Attempted count - Marked for Review count - Not Visited count

Allow the student to return to the test or confirm submission.

### 11.9 Timer and pause

-   Countdown timer showing remaining time.
-   All tests can be paused without a fixed pause limit, subject to
    server-side session rules.
-   Auto-save test progress.
-   If app closes or crashes, automatically restore the active test.
-   Show a warning at one minute remaining.
-   At zero, automatically submit.
-   Server time is authoritative; changing the phone clock must not
    extend test duration.
-   Practice tests use fixed time based on the configured question
    count.

### 11.10 Retakes and interruption

-   Unlimited retakes.
-   Save progress periodically and after answer changes.
-   Resume automatically after app interruption.
-   Ensure idempotent submission so retries do not create duplicate
    attempts.
-   Store attempt state securely and reconcile with server state.

------------------------------------------------------------------------

## 12. Scoring and Results

### 12.1 Result fields

-   Score
-   Accuracy
-   Correct answers
-   Incorrect answers
-   Unattempted answers
-   Time taken
-   Average time per question / questions per minute
-   Weak topics
-   Topic-wise and chapter-wise accuracy
-   Previous test comparison
-   Improvement suggestions
-   Rank/percentile where valid comparative data exists

### 12.2 Detailed review

After submission, show complete result and question-wise review: -
Student's selected answer - Correct answer - Detailed explanation -
Marks awarded/deducted - Topic/chapter - Bookmark/report actions where
appropriate

### 12.3 Rank and percentile

-   Do not fabricate ranks or percentiles.
-   Display only when enough valid comparison data exists.
-   Clearly identify the comparison group and time window.
-   Leaderboard is optional for students.

### 12.4 Shareable result card

Provide a shareable result card with only appropriate public
information. Never include private account details.

------------------------------------------------------------------------

## 13. Notes and Study Material

### 13.1 Structure

Chapter → Topic → Notes.

### 13.2 Formats

-   Short revision notes
-   Mind maps
-   Important facts / one-liners
-   Comparison tables
-   Maps and images
-   Diagrams
-   Historical timelines

### 13.3 Experience

-   Free access.
-   Selected screens may show carefully placed ads.
-   Adjustable font.
-   Normal and Comfortable Reading modes.
-   Hindi/English language toggle.
-   Global Hindi and English search.
-   Recently opened notes cached.
-   Source references remain Admin-only.

Detailed question explanations are mandatory for questions; this is
separate from the notes format.

------------------------------------------------------------------------

## 14. Flashcards

-   Admin-approved AI-generated flashcards only.
-   Sources: notes and important facts from the question bank.
-   Random card selection is the launch default, with a 20-card daily target.
-   Card flip to reveal answer.
-   Student self-assessment: Easy / Medium / Hard.
-   Store self-assessment for analytics.
-   SM-2/spaced repetition is not part of the launch baseline; it may be evaluated later as an opt-in revision mode only after product-owner approval and learning-data validation.
-   No student-facing AI.

------------------------------------------------------------------------

## 15. Mistake Book, Bookmarks and Weak Topics

### 15.1 Mistake Book

-   Include only incorrectly answered questions.
-   Practice mode uses previously incorrect questions.
-   Remove a question from the active Mistake Book after the student
    answers it correctly once.
-   Keep historical mistake records for analytics even after removal.

### 15.2 Bookmarks

-   Bookmark questions only.
-   Provide a dedicated Bookmarks section.
-   Allow unbookmarking.

### 15.3 Weak topics

Identify weak topics using: - Incorrect answers - Number of attempts -
Topic accuracy - Sufficient sample size

Refresh weak-topic analysis weekly.

------------------------------------------------------------------------

## 16. Progress and Reports

The Progress area should include:

-   Total questions solved
-   Accuracy
-   Correct/incorrect/unattempted totals
-   Average speed
-   Time spent
-   Daily target history
-   Study streak
-   Chapter-wise performance
-   Topic-wise performance
-   Weak topics
-   Previous test comparison
-   Weekly report
-   Monthly report
-   Optional leaderboard and rank

### 16.1 Streak rule

A day counts toward the study streak when the student solves at least 10
questions that day.

### 16.2 Gamification

-   No XP points.
-   No points-based reward economy.
-   No mandatory achievement-badge system.
-   Keep progress simple and meaningful.

### 16.3 Public profile

Only name, profile photo and leaderboard rank may be public.
Participation in the leaderboard is optional.

------------------------------------------------------------------------

## 17. Leaderboard

-   One common leaderboard across students.
-   Live updates where technically practical.
-   All eligible test attempts contribute.
-   Ranking based on accuracy percentage.
-   Display name and profile photo only.
-   Participation is optional.
-   Add fair comparison safeguards: minimum valid attempt count,
    consistent scoring rules and an appropriate comparison window.
    Accuracy based on very few questions should not dominate the
    ranking.
-   Avoid exposing phone numbers, DOB, email or private statistics.

------------------------------------------------------------------------

## 18. Notifications and Reminders

Supported notification types: - Daily quiz - Daily reminder at a
student-selected fixed time - Morning and evening daily-target reminders
if the target remains incomplete - Streak warning - Weekly report -
App/content updates

Rules: - Respect Android notification permission. - Respect user
preferences. - Avoid duplicate reminders after the daily target is
complete. - No quiet-hours schedule is required initially. - Request
notification permission contextually, not during the first welcome
screen.

------------------------------------------------------------------------

## 19. Monetization and AdMob

### 19.1 Primary model

Free, ad-supported app using Google AdMob.

### 19.2 Banner placements

Use anchored adaptive banners only on Home and Practice surfaces. Hide banners during active Quiz/Test, Notes, Flashcards, Admin and other focused reading/assessment screens. Never allow an ad to overlap navigation, question options or test controls. If a later experiment adds a result-screen placement, it must be separately approved and measured; it is not part of the baseline.

### 19.3 Interstitials

-   Between practice sessions / at natural breaks.
-   Never during an active test.
-   Low frequency with session-level caps.
-   Do not show immediately after every question or interrupt
    explanations.

### 19.4 Rewarded ads

Voluntary rewards may include extra practice questions or an extra mock test. Do not reward students with AI explanations: student-facing AI is explicitly out of scope.

The reward must be clearly described before the ad. Do not reward ad
clicks; reward only a completed eligible rewarded-ad view according to
AdMob policy.

### 19.5 Premium

Premium/ad-free subscription is undecided and is not a launch
dependency.

### 19.6 Ad implementation requirements

-   Use official AdMob SDK.
-   Use test ad unit IDs during development.
-   Configure production IDs only for release.
-   Implement consent/privacy requirements applicable to the audience
    and jurisdictions.
-   Handle no-fill and network errors gracefully.
-   Never block core study functionality because an ad failed to load.
-   Measure impressions, fill rate, revenue and retention without
    collecting unnecessary personal data.

------------------------------------------------------------------------

## 20. Referral

Provide a simple **Refer VIJETA** / **Invite Friends** feature.

-   Generate or display a referral code/link where supported.
-   Share through Android share sheet, including WhatsApp.
-   No cash, points, extra questions, free tests or any other referral
    reward.
-   Do not label it "Refer & Earn".
-   Referral tracking is optional and should be implemented only if it
    provides useful product analytics without unnecessary data
    collection.

------------------------------------------------------------------------

## 21. Admin System

### 21.1 Admin access

-   Web Dashboard
-   Android Admin App

### 21.2 Roles

1.  Super Admin
2.  Content Admin
3.  Reviewer

Apply role-based access control. Sensitive actions such as role changes,
publishing and source management must be permission-checked server-side.

### 21.3 Approval

-   Individual approval
-   Bulk approval
-   One authorized Admin approval is sufficient for publication, subject
    to role permissions.
-   No AI-generated content is automatically published without approval.

### 21.4 Publishing

-   Scheduled publishing.
-   Draft, processing, review, approved, scheduled, published, rejected
    and archived states.
-   Preserve version history and audit logs.

### 21.5 Admin analytics

-   Student registrations and active users
-   Question attempts and accuracy
-   Question quality and reports
-   Topic/chapter coverage
-   Ad impressions and revenue
-   Engagement and retention
-   Content generation and approval pipeline
-   Duplicate and rejection rates
-   App performance and crash trends

------------------------------------------------------------------------

## 22. Admin-Side AI Content Pipeline

### 22.1 AI access boundary

AI is available to Admin workflows only. Student app clients must not
contain Gemini API keys or direct student-accessible AI endpoints.

### 22.2 Admin upload formats

-   Camera photos
-   Multiple images
-   PDF
-   Scanned book pages
-   Excel/CSV question banks
-   Plain text
-   Word/DOCX
-   Previous-year papers

Only material that the Admin owns, has permission to use, or is legally
permitted to process may be uploaded and processed.

### 22.3 Input processing

Support both: - OCR/text extraction - Direct image understanding

Preserve upload metadata and original files according to storage, rights
and retention policy.

### 22.4 PYQ analysis

Admin uploads previous-year papers. The system extracts and analyses: -
Question formats - Topic and subtopic distribution - Difficulty
patterns - Recurring concepts - Exam-specific frequency - Wording and
structure patterns

Use this analysis to inform new question generation. The AI should
generate new questions from authorized study materials, not merely copy
prior paper questions.

### 22.5 Generation outputs

AI may generate: - MCQs - Detailed explanations - Notes - Flashcards -
Mind maps - Important facts - Topic-wise revision tests -
Assertion--Reason questions - True/False questions

### 22.6 Generation schedule and scope

-   Scheduled generation.
-   Weekly schedule.
-   Chapter-wise generation.
-   Generate alternatives when an answer cannot be confidently verified.
-   Admin can generate in batches or for a full chapter.

### 22.7 Web research

Web search is always used for relevant fact verification, references and
additional facts, subject to: - Prefer official government websites and
departments. - Use recognized books, universities and reputable news
organizations where appropriate. - Prefer authoritative and current
sources. - Latest information does not automatically outrank a more
authoritative source. - Resolve conflicts using source authority,
publication date, context and corroboration. - Preserve historical
context and old source records in the Admin panel. - Keep source URLs
and source metadata for traceability. - Do not display references to
students.

### 22.8 Trusted source categories

-   Official Government of Rajasthan websites
-   Rajasthan government departments and publications
-   Recognized books and publishers
-   Universities and academic institutions
-   Reputed news organizations
-   Other credible, verifiable sources

### 22.9 Quality and duplicate controls

Before review, automatically check: - Correct answer - Explanation
correctness - Factual consistency - Duplicate and semantic similarity -
Difficulty - Topic/chapter tags - Translation consistency - Source
evidence

Strict duplicate policy should block exact and near-duplicate content
pending reviewer resolution.

### 22.10 Human review and publication

Pipeline:

1.  Admin uploads source material.
2.  System extracts text/images.
3.  Admin uploads or selects PYQ reference papers.
4.  AI analyses exam patterns.
5.  AI generates content from authorized study material.
6.  Automated validation and duplicate checks run.
7.  Content enters Admin review queue.
8.  Reviewer/Admin edits, approves or rejects.
9.  Approved content is scheduled.
10. Content is published to students.
11. Version and source history are retained.

------------------------------------------------------------------------

## 23. Content Reporting and Moderation

Students can report: - Wrong question or answer - Incorrect
explanation - Outdated information - Hindi/English language issue -
Other issue

Reports should enter an Admin queue with: - Question ID and version -
Student report category - Optional student note - Relevant attempt
context - Resolution status - Admin action and audit trail

Do not expose the reporting student's private information to other
students.

------------------------------------------------------------------------

## 24. Performance, Caching and Network Behaviour

### 24.1 Loading UI

Use skeleton loading for lists, cards and dashboards. Avoid unnecessary
blocking spinners.

### 24.2 Cache policy

Cache: - Recently accessed questions and notes - Recently used/selected subject or chapter packs - Active test data and progress - Essential session data.

Use server-first, on-demand pack delivery. A downloaded pack is available offline while retained in the cache. Apply a bounded recent-pack/LRU policy rather than silently downloading every pack. Students may explicitly pin a pack if storage policy allows.

### 24.3 Internet disconnection

Hybrid behaviour: - Continue using available cached content where
safe. - Disable online-only functions while disconnected. - Show clear
connection status and retry controls. - Do not lose active test
answers. - Clearly indicate whether an answer is saved locally,
synchronized or pending.

### 24.4 Sync

-   Automatic background synchronization.
-   Retry safely after temporary network failure.
-   Use idempotent writes to avoid duplicate attempts or duplicated
    progress.
-   Resolve conflicts using server-authoritative versions and
    timestamps.
-   Do not silently discard unsynchronized student work.

### 24.5 Images

Use compressed images and appropriate dimensions. Prefer adaptive image
quality if it can be implemented without adding excessive complexity.

------------------------------------------------------------------------

## 25. Privacy, Security and Account Deletion

### 25.1 Analytics

Collect essential app usage and performance data only. Avoid unnecessary
tracking.

### 25.2 Account deletion

Provide student self-service account deletion.

Delete personal data and identifiable progress, subject to legal
retention requirements. Where legally and operationally appropriate,
retain only irreversibly anonymized aggregate learning statistics.
Explain deletion consequences before confirmation.

### 25.3 Security requirements

-   Firebase Authentication or equivalent secure Google sign-in
    integration.
-   Server-side role checks for Admin endpoints.
-   No secret API keys in Android app.
-   Secure token storage.
-   HTTPS for all network traffic.
-   Least-privilege database and storage rules.
-   Audit logs for Admin actions.
-   Rate limits for authentication, reports and sensitive endpoints.
-   Validate all incoming content and file uploads.
-   Protect against duplicate submissions and replayed actions.
-   Apply appropriate data retention and backup policies.

------------------------------------------------------------------------

## 26. Proposed Technical Architecture (To Be Validated by Repository Audit)

The following is a proposed direction based on the earlier project
context. It is not a claim that every component already exists or is
correctly implemented in the current repository.

### 26.1 Android client

Preferred direction: - Kotlin - Jetpack Compose - Material 3 -
Navigation Compose - ViewModel and repository pattern - Room for local
cache and active test persistence - DataStore for settings and small
preferences - WorkManager for retryable background synchronization -
Retrofit/OkHttp for API calls - Firebase Authentication for Google
sign-in - AdMob SDK for ads

### 26.2 Backend

Previously proposed: - Python FastAPI - Firebase/Firestore for relevant
structured data - Cloudflare R2 for larger compressed content assets,
where beneficial - Secure Admin endpoints - Gemini through the modern
`google-genai` SDK for Admin-only workflows - Google Search
grounding/research where supported and appropriate

Validate actual repository state, provider costs, data model and
security before finalizing.

### 26.3 Content delivery

Prefer server-authoritative content with versioned APIs. A possible
approach is: - Content manifest/version endpoint - Compressed content
responses where useful - Incremental updates - Integrity checks such as
SHA-256 where files are downloaded - Room cache/upsert - Retry and
synchronization using WorkManager

Since the product is primarily online, do not build a complicated
offline pack system unless measurements justify it.

### 26.4 Test attempt persistence

Store enough information to reproduce every result: - Student ID -
Test/session ID - Question IDs and versions - Selected answers -
Mark-for-review state - Per-question timestamps if needed - Start/end
server timestamps - Time allowance and remaining time - Marking scheme
snapshot - Score calculation version - Submission status -
Synchronization status

The server should validate the attempt and calculate or verify final
scoring.

### 26.5 Data modelling principles

-   Stable IDs for questions, topics, chapters and content versions.
-   Separate student-private data from public profile data.
-   Separate Admin/source metadata from student-facing content.
-   Store attempt-time question snapshots or immutable question
    versions.
-   Use server-side authorization for all sensitive operations.
-   Index queries used by dashboards, search and leaderboards.
-   Avoid unbounded reads and writes.
-   Batch writes within provider limits.
-   Define retention and deletion behaviour explicitly.

------------------------------------------------------------------------

## 27. Analytics and Product Metrics

Track only metrics needed to operate and improve VIJETA.

### 27.1 Learning metrics

-   Daily/weekly active students
-   Questions attempted
-   Accuracy by chapter/topic
-   Test completion rate
-   Daily target completion
-   Mistake Book resolution
-   Flashcard usage
-   Return frequency

### 27.2 Content metrics

-   Questions published by chapter/topic
-   Question attempt volume
-   Correct-response rate
-   Student reports
-   Duplicate detection rate
-   Admin rejection/edit rate
-   Content freshness
-   Coverage against PYQ topic patterns

### 27.3 Business metrics

-   Ad impressions
-   Ad fill rate
-   Ad revenue
-   Revenue per active user where measurable
-   Retention
-   Session frequency
-   Crash-free sessions

Do not optimize ad frequency at the expense of test integrity or student
trust.

------------------------------------------------------------------------

## 28. UI Design System

### 28.1 Visual direction

-   Minimal
-   Premium but restrained
-   Blue primary colour
-   System light/dark theme
-   Rounded cards and buttons
-   Subtle animations
-   Clean spacing and clear hierarchy
-   Hindi-first typography

### 28.2 Design references

Use the functional clarity of established EdTech apps while aiming for
the simplicity and restraint associated with Apple/Notion-style
interfaces. Do not copy proprietary UI assets or blindly reproduce web
layouts in Android.

### 28.3 Accessibility

Confirmed: - Adjustable font size - Android display/font scaling support

Recommended engineering baseline: - Adequate contrast - TalkBack labels
and focus order - Do not communicate correctness using colour alone -
Respect system reduced-motion preferences - Touch targets suitable for
mobile use

These are implementation recommendations to validate during UI design.

------------------------------------------------------------------------

## 29. Suggested Release Scope

### 29.1 Launch-critical features

1.  Google login and student profile
2.  Home dashboard
3.  Chapter/topic catalogue
4.  Question bank and question details
5.  Daily Quiz
6.  Topic Practice
7.  50-question Mock Test
8.  Custom Test
9.  Timer, pause, save/resume and submission
10. Scoring and detailed result review
11. Notes
12. Flashcards
13. Mistake Book
14. Bookmarks
15. Progress dashboard
16. Settings and marking scheme
17. Admin content management
18. Admin approval workflow
19. Admin-side AI generation and PYQ pattern analysis
20. AdMob placements with frequency controls
21. Essential notifications
22. Account deletion and privacy controls

### 29.2 Features that can follow after stable launch

-   More advanced leaderboard analytics
-   Monthly report refinements
-   Advanced content coverage dashboards
-   Adaptive image quality
-   Referral analytics
-   Additional admin automation
-   Premium/ad-free plan, if business evidence supports it

------------------------------------------------------------------------

## 30. Development Roadmap

### Phase 0 --- Repository and architecture audit

**No code changes until this audit is complete.**

-   Inspect the current VIJETA repository.
-   Identify app architecture, modules, navigation and build
    configuration.
-   Audit existing screens and feature completeness.
-   Inspect Room schema, migrations and local persistence.
-   Inspect backend endpoints, authentication and database rules.
-   Inspect current AI integration and ensure student-side AI access is
    absent.
-   Inspect AdMob implementation and test/production configuration.
-   Identify crashes, broken flows, TODOs, dead code and security risks.
-   Compare existing implementation against this PRD.
-   Mark each requirement as Existing / Partial / Missing / Needs
    Validation.
-   Produce prioritized P0--P4 recommendations with exact repository
    paths and evidence.

### Phase 1 --- Critical foundations

-   Fix build and runtime issues.
-   Secure authentication and Admin authorization.
-   Finalize database entities and migrations.
-   Implement robust test attempt persistence.
-   Implement server-authoritative timer and scoring.
-   Implement reliable content APIs and cache/sync.
-   Add error, loading and empty states.
-   Add automated tests for scoring and test lifecycle.

### Phase 2 --- Core student experience

-   Home dashboard
-   Practice navigation
-   Chapter/topic discovery
-   Daily Quiz
-   Topic Practice
-   Mock Test
-   Custom Test
-   Question palette and five-option behaviour
-   Result and review
-   Notes
-   Flashcards
-   Mistake Book
-   Bookmarks
-   Progress and reports

### Phase 3 --- Admin and AI content operations

-   Admin roles and permissions
-   Source upload pipeline
-   OCR and image understanding
-   PYQ extraction and pattern analysis
-   Chapter-wise generation
-   Verification and duplicate detection
-   Review queue and bulk approval
-   Scheduled publishing
-   Source/version history

### Phase 4 --- Monetization and retention

-   AdMob banner placements
-   Natural-break interstitials
-   Rewarded ads for extra practice/mock test
-   Notification preferences and reminders
-   Optional leaderboard
-   Referral sharing without rewards

### Phase 5 --- Release hardening

-   Security review
-   Privacy and account deletion testing
-   Performance and low-network testing
-   Accessibility review
-   Crash monitoring
-   Database backup/restore validation
-   Ad policy compliance
-   Play Store release preparation
-   Signed Android App Bundle
-   Release checklist and support process

------------------------------------------------------------------------

## 31. Acceptance Criteria

VIJETA should not be considered launch-ready until the following are
verified:

### Authentication and profile

-   Google login works reliably.
-   Optional profile completion works.
-   Multiple exam selection is saved.
-   One-device session policy is enforced.
-   Private fields are not exposed publicly.

### Questions and tests

-   A question has four answer choices plus E = Not Attempted.
-   E produces zero marks and is distinct from an unanswered question.
-   Mark for Review works for answered and unanswered questions.
-   Palette states are accurate.
-   Free navigation works.
-   Timer cannot be extended by changing device time.
-   App interruption does not lose answers.
-   Submission is idempotent.
-   Scoring uses the attempt's stored marking scheme.
-   Result review shows correct answers and detailed explanations.

### Content

-   Only approved content is published.
-   Questions have valid chapter/topic tags.
-   Source metadata is retained in Admin.
-   Exact and near-duplicate checks operate.
-   Unverified facts are held or replaced with alternatives.
-   Hindi rendering is correct on supported devices.

### Monetization

-   No ads appear inside active tests.
-   Interstitials are frequency-capped and shown only at natural breaks.
-   Rewarded ads grant the promised in-app reward only after eligible
    completion.
-   Core learning remains usable if ads fail.

### Admin and AI

-   Students cannot access Admin AI endpoints.
-   Admin roles are enforced server-side.
-   Uploads are validated.
-   AI output cannot publish without approval.
-   PYQ papers are used for internal pattern analysis, not exposed as a
    student PYQ section.
-   Source and content version history is retained.

### Reliability and privacy

-   Recent content cache behaves as specified.
-   Active test progress survives network loss and app restart.
-   Account deletion works and respects applicable retention
    obligations.
-   Crash and performance analytics collect only necessary information.

------------------------------------------------------------------------

## 32. Important Decisions Register

  -----------------------------------------------------------------------
  Area                                Confirmed decision
  ----------------------------------- -----------------------------------
  Product scope                       Rajasthan GK only

  Exams                               RAS, CET, Patwar, REET, Grade 3,
                                      Police, 1st Grade and other
                                      Rajasthan exams

  Question bank                       Shared across exams

  Language                            Hindi-first, English toggle

  Launch questions                    Approximately 10,000

  PYQ                                 Admin-side pattern analysis only;
                                      no student PYQ section

  AI                                  Admin-side only; no student AI

  AI generation                       Admin source material + PYQ pattern
                                      analysis

  Approval                            Admin approval required before
                                      publication

  AI schedule                         Weekly, chapter-wise

  Web research                        Always for relevant verification
                                      and references

  Duplicate policy                    Strict exact and semantic duplicate
                                      blocking

  Daily Quiz                          10 questions, 15 minutes

  Topic Practice                      10 questions, 15 minutes

  Mock Test                           50 questions, 60 minutes

  Custom Test                         Topic, difficulty and question
                                      count

  Navigation                          Home, Practice, Progress

  Question layout                     One question per screen

  Options                             A/B/C/D + E Not Attempted

  Marking default                     +2 / −2/3 / 0

  Marking settings                    Student-configurable

  Pause                               Unlimited

  Retakes                             Unlimited

  Test recovery                       Automatic

  Result                              Full score and question-wise review

  Mistake Book                        Incorrect questions only; remove
                                      after one correct answer

  Flashcards                          Admin-approved, random selection,
                                      20/day; no SM-2 at launch

  Streak                              Minimum 10 questions/day

  Leaderboard                         Optional, common, accuracy-based

  Login                               Google only

  Devices                             One active device

  Profile privacy                     Name/photo/rank only on public
                                      profile

  Mobile number                       Admin-only

  Analytics                           Essential only

  Backup                              Cloud

  Account deletion                    Student self-service

  Monetization                        AdMob primary

  Banners                             Home and Practice only; hidden
                                      during focused test/reading screens

  Interstitials                       Between sessions, low frequency

  Rewarded ads                        Extra practice and extra mock test

  Premium                             Undecided; not launch-critical

  Referral                            Invite/share only; no rewards

  Offline                             Online-first hybrid; recent cache,
                                      on-demand packs and test resilience

  Loading                             Skeleton

  Cache                               Recent content and active test

  UI                                  Minimal, blue, rounded, subtle
                                      animations

  Theme                               Follow system; minimal blue UI

  Font                                Adjustable Devanagari

  Notes                               Normal and Comfortable reading
                                      modes

  Search                              Global, grouped results, recent
                                      suggestions

  Home                                Greeting, prominent target,
                                      continue learning, compact streak,
                                      weak-topic recommendations
  -----------------------------------------------------------------------

------------------------------------------------------------------------

## 33. Open Items for Technical Validation

These are not reasons to restart product discovery. Resolve them during
repository audit and architecture planning:

1.  Confirm the exact current repository architecture and which proposed
    technologies are already present.
2.  Confirm backend hosting, database costs and storage limits.
3.  Confirm whether leaderboard ranking uses all attempts or a defined
    rolling period; implement minimum-attempt fairness.
4.  Define the exact custom-test duration rule.
5.  Define how students configure positive and negative marks, including
    allowed ranges and validation.
6.  Confirm the recovery/mobile-account process compatible with
    Google-only login.
7.  Confirm the legal/privacy requirements for account deletion,
    analytics, AdMob consent and uploaded source material.
8.  Choose the final Hindi and English fonts after rendering tests and
    licence review.
9.  Confirm whether English translations are generated automatically and
    then reviewed for high-risk factual content.
10. Set operational thresholds for question difficulty recalculation and
    semantic duplicate detection.
11. Define exact rewarded-ad reward quantities and daily caps.
12. Define minimum data volume before showing ranks, percentiles and
    performance comparisons.

------------------------------------------------------------------------

## 34. Final Product Definition

VIJETA is a minimal, blue-themed, Hindi-first Rajasthan GK preparation
app with a shared, high-quality question bank for Rajasthan competitive
examinations. It offers structured practice, timed tests, detailed
explanations, notes, flashcards, mistake-based revision and meaningful
progress analytics.

Its differentiation comes from: - Rajasthan GK focus across multiple
exams - PYQ-informed topic and question-pattern intelligence -
Admin-controlled AI content creation with human approval - Strong
question quality and duplicate prevention - Reliable test engine and
recovery - Clean Hindi-first experience - Low-friction,
budget-conscious, ad-supported access

**The next execution step is a source-level audit of the existing VIJETA
repository against this document. Do not begin broad implementation
until the audit identifies what already exists, what is incomplete and
what needs redesign.**


------------------------------------------------------------------------

# PART II — Consolidated Engineering Execution Specification

## 35. Delivery Protocol and Quality Gates

Execute in order. Do not skip a gate or claim success without actual command output. If a gate fails, diagnose and fix the failure before proceeding. Repository audit is read-only; implementation starts only after the baseline is understood.

1. **Gate 0 — Read-only repository audit:** inspect the actual VIJETA source, build configuration, tests, backend, data assets, Firebase rules and current Git state. Record baseline build/test results before edits.
2. **Step 1 — Critical correctness, backend/API wiring, Notes and AdMob:** Room scoring precision, backend security/correctness, Retrofit/OkHttp, WorkManager, Notes restoration, ad configuration and repository cleanup.
3. **Step 2 — Server-first content delivery and Admin AI:** idempotent seed migration, R2 manifest/packs, on-demand Room cache, Google Search Grounding, staging/review/publish queue.
4. **Step 3 — Compose design system and learning UX:** onboarding, reusable primitives, typography, flashcards (random launch mode), bookmarks/mistakes, dashboard, 17-point visual polish.
5. **Step 4 — Release hardening:** security, privacy, deployment docs, performance, accessibility, release build and final test suite.

### 35.1 Required verification commands

Run from the correct repository/backend working directories and record full results:

```bash
pytest app/backend/
./gradlew testDebugUnitTest assembleDebug
```

Run the narrower step gates as well. Also run static checks/lint tasks if configured. Do not claim a test passes if dependencies, secrets, network or emulator requirements prevented execution; report the exact blocker.

## 36. Repository Baseline and Evidence Rules

Before modifying files:

- Clone/open the exact repository URL supplied by the product owner.
- Record branch, commit SHA, working-tree status and top-level structure.
- Inspect Gradle modules, dependency versions, `AndroidManifest.xml`, `app/build.gradle.kts`, Kotlin packages, Room entities/DAOs/migrations, DataStore, repositories, ViewModels, Compose screens, navigation and tests.
- Inspect `app/backend/main.py`, requirements, backend tests, Firestore rules/indexes, R2 helpers, deployment files and environment-variable handling.
- Search for all seed assets and duplicate public assets; measure APK/AAB size before and after migration.
- Trace actual call paths end-to-end. A class existing in the repo does not prove that it is wired into production navigation or runtime.
- Label every finding **Working / Partial or Disconnected / Missing / Risk** and cite exact repository paths and symbols.
- Preserve architecture that is already working. Do not blindly replace working implementations to match a proposed class name.

## 37. Step 1 — Correctness, API Integration, Notes and AdMob

### 37.1 Room scoring precision

If the verified current schema is Room v4:

- Change `QuizAttemptEntity.score` from integer to `Double`/SQLite `REAL`.
- Add `positiveMarks: Double`, `negativeDeduction: Double`, `maxScore: Double`, and `markingScheme: String` (default identifier such as `RPSC_2_NEG_2_3`).
- Set database version to 5 and `exportSchema = true`.
- Implement `MIGRATION_4_5` without dropping attempt history. If a historical integer score cannot be reconstructed into full precision, preserve the old value as a numeric score and backfill only fields whose meaning is known; do not fabricate historical positive/negative breakdowns.
- Update DAO queries, repositories, ViewModels, serializers and tests. Use `Double` throughout score/percentile/result calculations and format only at the UI boundary.
- Snapshot each attempt's positive/negative marks and scheme so changing Settings does not rewrite old results.

Tests: fractional negative-marking examples, zero/unattempted handling, migration with existing rows, serialization round trips and result-screen formatting.

### 37.2 FastAPI backend corrections

Verify actual endpoint names and request/response contracts before changing them. Target requirements:

- `verify_admin`: verify Firebase ID token and require server-verified Custom Claim `admin == true` (or an explicitly configured, audited bootstrap process). Never rely on a hardcoded email bypass.
- `admin_import`: commit Firestore batches in chunks of at most 450 writes; validate payload sizes, IDs and schema; support dry-run and idempotency.
- `submit_quiz`: validate attempt ownership, question IDs/versions, marking snapshot and submission idempotency. Calculate percentile from real comparable stored attempts only; return unavailable/null until sample sufficiency and cohort rules are met. Never hardcode rank/percentile.
- `rebuild_and_upload_pack`: use environment configuration including `R2_PUBLIC_BASE_URL`; upload versioned compressed pack and `packs/manifest.json` to R2; update the authoritative manifest only after successful upload; verify object metadata and SHA-256.
- `admin_enrich`: replace template placeholders with real Admin-side Gemini enrichment for Hindi/English question and explanation fields; stage results for review rather than publishing directly.
- Add mocked backend tests for Firestore, R2 and Firebase Auth. Never require live production secrets in unit tests.

### 37.3 Android API and background sync wiring

Add or adapt Retrofit/OkHttp API components only if no equivalent exists:

- `AuthTokenInterceptor.kt`: attach a fresh Firebase ID token to protected requests; handle token refresh and 401 responses safely.
- `VijetaApiService.kt` and `ApiClient.kt`: typed API contracts, timeouts, retry policy and safe error mapping.
- `ContentPackSyncRepository.kt`: fetch manifest, compare pack versions, download selected/required packs, verify SHA-256 before decompression, parse safely and transactionally upsert Room content.
- `ContentSyncWorker.kt`: `NetworkType.CONNECTED`, unique work, bounded retries/backoff, cancellation support and progress reporting.
- `ProgressSyncWorker.kt`: sync pending attempts/mistakes idempotently; mark `SYNCED` only after server acknowledgement; retain pending local state on failure.
- Keep recent content and active test state in Room. Use DataStore for manifest/pack version metadata and user preferences. Avoid an unbounded Firestore realtime listener for the full approved question bank when versioned pack delivery is used.
- Keep active quiz recovery independent from content-pack refresh. A manifest update must not mutate an in-progress attempt's question snapshot.

### 37.4 AdMob and privacy hardening

- Use Google test IDs in debug and production IDs only in release configuration. Keep app ID manifest configuration environment/build-variant aware.
- Use anchored adaptive banners only on Home/Practice. Collapse the reserved height when offline/no-fill/failed. Hide ads during active tests, Notes, Flashcards and Admin.
- Interstitial: only after a completed session at a natural break; require more than two completed quizzes, at least two quizzes since the last interstitial and at least 10 minutes since the previous display. Persist cooldown safely and frequency-cap per session/day.
- Rewarded ads are voluntary and may unlock a clearly stated quantity of extra practice questions or an extra mock test. Never reward clicks. No rewarded AI explanations.
- Respect applicable consent requirements, child/teen audience settings if relevant, privacy disclosures and Play policies. Never let ad failure block studying.
- Set `android:allowBackup="false"` only after confirming this matches the intended backup/recovery policy; cloud progress backup is still required server-side. Avoid disabling backups blindly if it would break an explicitly required user recovery feature.

### 37.5 Notes and repository hygiene

- Restore/complete `NotesScreen.kt` only after checking whether an equivalent screen exists elsewhere.
- Use `NoteDao`/repository flows, chapter/topic filters, Hindi/English search, question-only bookmarks where specified, and adjustable `A− / A+` reading size bound to preferences.
- Support Normal and Comfortable reading modes; preserve Unicode Devanagari shaping and line spacing.
- Remove only confirmed generated Testbook screenshot artefacts from repository root; update `.gitignore` narrowly. Never delete unknown user assets based only on a filename glob without listing and verifying candidates.

## 38. Step 2 — Server-First Content, Thin APK and Admin AI

### 38.1 Seed migration

Create `app/backend/migrate_seed_to_server.py` only after inspecting the actual seed schemas and backend helpers. Requirements:

- Read the existing notes, flashcards and MCQ seed files if present; validate actual record counts rather than assuming 1,015 / 1,320 / 6,746.
- Normalize records with stable deterministic IDs, content type, chapter/topic mapping, `updatedAt`, source metadata and schema version.
- Legacy IDs such as `itihas`, `bhugol`, `kala_sanskriti`, `rajvyavastha`, `arthvyavastha`, `samanya_gyan` must be mapped into the agreed Chapter → Topic taxonomy. They must not reintroduce a student-facing six-subject hierarchy unless the product owner approves it.
- Use idempotent upserts and Firestore batches of no more than 450 writes. Emit dry-run counts, skipped/invalid records and a migration report.
- Build packs only after successful writes and validate every manifest entry against an uploaded R2 object.
- Script must be safe to rerun and must not duplicate records.

### 38.2 Pack delivery and cache policy

- APK contains no bundled study-material seed JSON after successful migration and verification.
- Backend is the source of truth. R2 serves versioned `.json.gz` packs and a manifest; Firestore stores structured canonical content/metadata as appropriate.
- Initial launch: fetch manifest and a small starter pack in background; do not block Home on a fake loading screen. Show truthful progress stages (manifest, download, integrity check, local save).
- On-demand: when a student opens a chapter/topic not cached, offer/download its relevant pack with a progress indicator.
- Verify SHA-256 before decompression; validate decompressed schema/size limits; use transactional Room upserts.
- Keep recently used packs and active test content. Use a bounded LRU/cache quota and safe eviction that never deletes an active test snapshot or pinned/recently needed content.
- If offline and no relevant cached content exists, show a clear retry state. If cached content exists, allow it to be studied offline and queue progress for automatic sync.
- Manifest updates should be delta/version aware; download only changed packs. Support interrupted download resume/retry where feasible.

### 38.3 Admin-only Gemini + Google Search Grounding

- Replace legacy `google-generativeai` only after verifying installed SDK use and pin compatible `google-genai` version in backend requirements.
- Read model name from `GEMINI_MODEL_NAME`; do not hardcode API keys in Android or source control.
- Add protected `POST /v1/admin/ai/generate-from-material` with subject/chapter/topic, optional server note IDs or raw text, MCQ/flashcard counts and web-search toggle (enabled by default for fact verification).
- Generate MCQs, flashcards and concise note additions grounded first in Admin-provided authorized material. Use Google Search Grounding for relevant verification/current facts and extract grounding/source URLs from response metadata where available.
- Output strict schema: Hindi question/options/explanation, English equivalents when required, correct index, chapter/topic, difficulty, source references, web addition note and provenance.
- Treat search results as evidence requiring verification; newest does not automatically mean most authoritative. Prefer official Rajasthan government/RPSC/RSSB sources and recognized books/universities; retain historical context and original source version.
- Run exact and semantic duplicate detection. Flag uncertain answers and generate alternatives rather than forcing unsupported content.
- Store output in `ai_staging_queue` with `PENDING_REVIEW`. Never publish automatically.
- Add protected queue list, approve/edit-and-publish, reject/delete endpoints. Approval checks role/permissions, writes audit logs, publishes canonical content and rebuilds the affected pack.
- PYQ uploads are for pattern analysis only. Generate original questions in comparable styles from authorized study material; do not republish entire copyrighted PYQ papers to students.
- Weekly chapter-wise generation is the default schedule. Admin may trigger manual runs when needed; cost limits and quotas are required.

### 38.4 Admin UI

- AI generator: chapter/topic/source selection, raw text/document upload where supported, Google Search toggle, requested MCQ/flashcard counts, cost/usage warning, generated count and duplicate/uncertainty summary.
- Review queue: content preview, source URLs, web-addition explanation, duplicate warnings, edit, approve/publish and reject.
- Bulk import: dry-run diff, validation errors, duplicate report, chunk progress, publish confirmation.
- Admin bulk pipeline stepper: Upload → Validation → Review → R2 Publish.
- Reported questions queue: report reason, question version, student context limited to authorized admins, resolution status and audit history.

## 39. Step 3 — Onboarding, Compose Primitives and Visual Polish

### 39.1 Welcome and onboarding

- Welcome precedes sign-in wall and previews the real app experience, including a representative quiz card and scorecard with the configured marking scheme.
- Use concise Hindi value proposition and one dominant CTA. Keep login visible but secondary.
- After Google authentication, ask multiple target exams and daily target; default 25. Goal naming/playlist creation is optional, prefilled and skippable.
- Begin progress indicator at 20% only as a deliberate onboarding presentation choice; do not misrepresent backend work or completed setup.
- Final sync stage must reflect actual manifest and starter-pack state. If offline, explain and let the user continue to cached portions or retry.
- Home's hero task should be generated from real available content, e.g. a 10/15-question topic drill with honest estimated duration based on observed timing, not a hardcoded promise.
- First-win celebration is subtle and accessible. Prompt for reminders/feedback only after a completed drill; no first-launch notification permission request.

### 39.2 Shared Compose primitives

Standardize in `ui/components/`, reusing Material 3 where appropriate:

1. Modal bottom sheet for exam selector, question palette, analytics, report issue and settings.
2. Snackbar/short bottom feedback for bookmark, draft recovery and pack update.
3. Segmented controls for theme, language and result filters.
4. Contextual FAB only when it does not compete with navigation or ads.
5. Filter chips with at least 48dp touch target.
6. Compact badges for marks, offline availability and new pack state.
7. Empty states with one clear action and no dead-end illustration.
8. Four-stage Admin import/publish stepper.
9. Horizontal pager with page dots for onboarding/featured cards.
10. Sticky chapter/topic headers in long Notes/Practice lists.
11. Dismissible coach-mark/tooltip for negative marking and question palette.
12. Canvas-based animated progress ring for target/readiness/result.

Use accessible semantics, keyboard/focus support and minimum touch targets. Avoid creating custom primitives where Material 3 already provides a robust component.

### 39.3 Ethical learning psychology

- Identity line is derived from selected exam(s) and target, e.g. regular practice for selected RAS/CET goal; no shame language.
- Results show incorrect-answer deduction and marks protected by unattempted questions as neutral information, not guilt or pressure. Compute both from the attempt's actual marking snapshot.
- Daily facts/quick drills rotate only among verified, approved content. Avoid fake urgency or fabricated “most difficult” claims.
- Show Monday–Sunday weekly reset progress alongside 14-day consistency view; missed days should not erase longer-term progress.
- Social proof must use real provenance/metadata such as verified exam/year tags. Never invent live user counts, rankings or popularity claims.

### 39.4 Mandatory 17-point visual audit

Apply to Home, Practice, Notes, Quiz, Results, Flashcards and Admin:

1. Shared 16dp screen margin and 16dp card padding/alignment grid.
2. CTA labels one line, no awkward wrapping; use concise Hindi labels and ellipsis only where appropriate.
3. Isolate quiz timer updates in a leaf composable; subtle 150–250ms motion; avoid heavy blur.
4. Cohesive slate/blue hue ramp in light and dark; hairline borders instead of muddy shadows.
5. Restrained multi-stop gradients only on hero/spotlight surfaces.
6. Tabular numerals for timers/scores/palette numbers where supported by chosen font.
7. Apply alpha to parent group for overlapping fades to prevent child bleed-through.
8. Reserve cobalt/amber accents for primary action, active state and key insight.
9. Maintain >=4.5:1 text contrast where WCAG applies, plus visible focus states.
10. Test all Rows/LazyRows at 360dp width; no accidental horizontal overflow.
11. Devanagari font >=12sp for dense supporting text, Normal/Medium minimum weight, comfortable line height; respect system scaling.
12. Apply safe drawing/window insets consistently, including sheets and bottom navigation.
13. Align Hindi bullets, quote marks and numbered lists optically.
14. Use clear action-oriented Hindi microcopy.
15. Use subtle tinted 1dp borders or restrained elevation; no harsh black shadows.
16. Shareable scorecard contains VIJETA branding and score summary but no phone, email, DOB or other personal data.
17. Check all interactive states (pressed, focused, disabled, loading, error, empty) in both themes.

## 40. Step 4 — Release, Security and Operational Hardening

- Confirm release minification/resource shrinking and keep rules only for models/reflection paths actually required.
- Use Play Integrity App Check in release if supported and configured; debug provider for local development.
- Document required environment variables and secret setup; never commit `.env` or credentials.
- Add Admin Custom Claim setup instructions and least-privilege role management.
- Document seed migration, pack rebuild, Cloud Run deploy, R2 configuration and signed AAB build.
- Test 2–3 GB RAM devices, 360dp compact width, low bandwidth, offline first launch, process death during quiz, interrupted download, retry, duplicate submission and server conflict.
- Verify accessibility, TalkBack labels, font scaling, contrast and touch targets.
- Confirm consent, privacy policy, account deletion, retention and analytics minimization.
- Final verification includes backend pytest suite, Android unit tests and debug assembly. Run release bundle when signing configuration is available.

## 41. Required Configuration and Endpoint Contracts (Proposed; Validate Against Repo)

### 41.1 Environment variables

Backend deployment may require:

- `R2_BUCKET_NAME`
- `R2_ENDPOINT_URL`
- `R2_ACCESS_KEY_ID`
- `R2_SECRET_ACCESS_KEY`
- `R2_PUBLIC_BASE_URL`
- `GEMINI_API_KEY`
- `GEMINI_MODEL_NAME`
- Firebase Admin credentials via the deployment's secure identity mechanism

Android build configuration may require:

- `BACKEND_BASE_URL`
- `CDN_MANIFEST_URL`
- Debug/test and release AdMob identifiers

All values must be injected through secure CI/Gradle/Cloud Run configuration. No secrets in Git or APK.

### 41.2 Proposed API surface

Existing routes must be inspected before adding aliases or duplicates. Target capability set:

- Public/authenticated manifest retrieval.
- Protected Admin import/dry-run/publish.
- Protected Admin enrichment and AI generate-from-material.
- Protected Admin AI queue list/approve/reject.
- Protected Admin reported-question list/resolve.
- Authenticated quiz attempt submission and progress sync.
- Admin content patch/delete with audit trail.

Use typed request/response models, pagination, rate limits, idempotency keys and versioned schemas.

## 42. Read-Only Repository and Reference Benchmark Research Blueprint

This research work is a separate audit deliverable. It must be completed against actual source code before making claims about what VIJETA already implements. No source changes are allowed during this audit phase.

### 42.1 Primary repository

- https://github.com/collabwithsamyak-bot/Vijeta-app-ai-studio

### 42.2 UI/design references

1. https://github.com/shadcn-ui/ui
2. https://github.com/keenthemes/reui
3. https://github.com/satnaing/shadcn-admin
4. https://github.com/magicuidesign/magicui
5. https://github.com/DavidHDev/react-bits
6. https://github.com/tremorlabs/tremor
7. https://github.com/ibelick/motion-primitives
8. https://github.com/themesberg/flowbite-react

### 42.3 Exam/LMS/flashcard references

9. https://github.com/FEDERIN/exam-engine-web
10. https://github.com/psbugs/frontend-test-series
11. https://github.com/chintan-golakiya/online-exam-portal
12. https://github.com/viral-openxcell/learning_management_system
13. https://github.com/kaihuang1425/flashcard
14. https://github.com/vs-front-end/think-cards

### 42.4 Research outputs

A. Existing Architecture Assessment: verified stack, data flows, strengths, defects, security and scalability gaps.

B. Current Feature Audit: Working / Partial or Disconnected / Missing, with exact VIJETA file paths and symbols.

C. UI/UX mapping: at least 40 specific screen-level improvements across Home, dashboard, subject/topic selection, quiz, palette, results, notes, flashcards, Admin, navigation, typography, color, motion, accessibility and responsive behaviour. Map each reference pattern to native Compose/Material 3; do not add React packages to Android.

D. EdTech source comparison: for each adopted recommendation, provide (1) reference repo + exact file path, (2) verified behaviour, (3) current VIJETA implementation + path, (4) gap/improvement, (5) integration approach in existing architecture, (6) complexity and priority. Include a “What NOT to Copy” section.

E. At least 50 ranked actionable recommendations, ordered by impact vs complexity and with duplicate ideas removed.

F. Admin/AI opportunities: source ingestion, OCR/vision, PYQ pattern analysis, duplicate detection, factual verification, quality scoring, dry-run diff and review workflows. Student-facing AI remains excluded.

G. Architecture/performance plan for 2–3GB Android devices, 100k+ MCQs, thousands of students, concurrent attempts, large imports, caching, API pagination, Firestore/R2 cost, security and background jobs.

H. Competitor differentiation: distinguish verified public observations from product recommendations; focus on Rajasthan GK quality, PYQ-informed coverage, Hindi usability and reliability.

I. Roadmap P0–P4. Every roadmap item must include: Name; Problem Solved; Why VIJETA Needs It; How It Works; Student Benefit; Technical Approach; Complexity; Priority; Dependencies.

J. Top 15 highest-impact improvements.

K. Ideal VIJETA product vision.

### 42.5 Platform translation and evidence constraints

- UI repos may use React/Tailwind/shadcn. Translate concepts into Kotlin/Compose/Material 3 equivalents; do not port web libraries into Android.
- Inspect actual source files, not just README screenshots or repository descriptions.
- Cite exact paths, classes/functions and relevant implementation details. Distinguish direct observations from recommendations.
- Do not claim a reference implementation is better without evaluating its trade-offs, maintenance, accessibility and mobile fit.
- Do not make claims about Apple, Notion, Linear or Testbook internals without verifiable evidence; use them only as conceptual benchmarks unless source evidence exists.

## 43. Final Acceptance Matrix

| Area | Pass condition |
|---|---|
| Content source | APK contains no study-material seed JSON after migration; backend/CDN is canonical. |
| Sync | Manifest/pack versions, SHA-256, decompression validation, Room transaction and retry all work. |
| Offline resilience | Recently used/downloaded content and active tests survive disconnection; uncached content gives a clear retry state. |
| AI boundary | Only authorized Admin endpoints can call Gemini; no student AI endpoint or client key. |
| AI publication | All generated content remains staged until authorized Admin approval. |
| PYQ | Admin-only pattern analysis; no student PYQ section. |
| Scoring | Fractional negative marks remain precise and reproducible after migration and sync. |
| Ads | No active-test ads; banners only approved surfaces; interstitial cooldown enforced; rewarded benefits are non-AI. |
| UI | Both system themes, 360dp width, Hindi shaping, font scaling, contrast and focus states pass. |
| Recovery | Test answers and pending sync survive process death/network loss; submission is idempotent. |
| Privacy | Mobile number Admin-only; public profile limited; self-service deletion and essential analytics. |
| Quality | Backend pytest and Android unit/build gates pass; failures are documented and resolved before release. |

------------------------------------------------------------------------

*End of consolidated VIJETA v2 master specification.*

