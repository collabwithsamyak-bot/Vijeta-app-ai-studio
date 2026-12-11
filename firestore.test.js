const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "its4samyak@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("published_content").where("status", "==", "APPROVED").get());
  await assertFails(db.collection("ai_exam_jobs").get());
  await assertFails(db.collection("ai_pattern_blueprints").get());
  await assertFails(db.collection("ai_review_queue").get());
});

test("User profile: owner create, partial update, cross-user denial, and ghost field denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      email: "alice@example.com",
      totalSolved: 0,
      totalCorrect: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Shadow update / ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid stats update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalSolved: 25,
      totalCorrect: 20,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: new Date(Date.now() - 500) }));
});

test("Quiz attempts, mistakes, bookmarks, and flashcard reviews: owner CRUD and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 3000);

  const attemptRef = aliceDb.collection("users").doc(ALICE_UID).collection("quiz_attempts").doc("attempt_1");
  await assertSucceeds(
    attemptRef.set({
      userId: ALICE_UID,
      subjectId: "itihas",
      topicHi: "1. पुरातत्विक स्थल एवं प्राचीन सभ्यताएँ",
      setIndex: 0,
      mode: "SET",
      questionIds: ["mcq_1", "mcq_2"],
      answers: { mcq_1: 1 },
      markedIds: [],
      currentIndex: 0,
      remainingSeconds: 1200,
      durationSeconds: 1500,
      status: "IN_PROGRESS",
      score: 0,
      correctCount: 0,
      incorrectCount: 0,
      skippedCount: 0,
      timeConsumedSeconds: 300,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Complete attempt
  const doneTs = new Date(Date.now() - 500);
  await assertSucceeds(
    attemptRef.update({
      answers: { mcq_1: 1, mcq_2: 2 },
      currentIndex: 1,
      remainingSeconds: 900,
      status: "COMPLETED",
      score: 2,
      correctCount: 2,
      incorrectCount: 0,
      skippedCount: 0,
      timeConsumedSeconds: 600,
      completedAt: doneTs,
      updatedAt: doneTs,
    })
  );

  // Terminal state lock: non-admin cannot mutate COMPLETED attempt
  await assertFails(
    attemptRef.update({
      score: 99,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Mistakes, bookmarks, flashcards
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mistakes").doc("mcq_1").set({
      userId: ALICE_UID,
      mcqId: "mcq_1",
      subjectId: "itihas",
      topicHi: "1. पुरातत्विक स्थल एवं प्राचीन सभ्यताएँ",
      wrongCount: 1,
      lastSelectedIndex: 2,
      status: "WRONG",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("NOTE_n1").set({
      userId: ALICE_UID,
      itemType: "NOTE",
      itemId: "n1",
      subjectId: "bhugol",
      topicHi: "राजस्थान में संभागीय व्यवस्था",
      titlePreview: "राजस्थान में संभागीय व्यवस्था का इतिहास",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("flashcard_reviews").doc("fc_1").set({
      userId: ALICE_UID,
      cardId: "fc_1",
      subjectId: "bhugol",
      reviewState: "MASTERED",
      repetitionCount: 1,
      easeFactor: 2.5,
      intervalDays: 3,
      nextReviewEpochMs: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("quiz_attempts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("mistakes").get());
  // Owner list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("quiz_attempts").get());
});

test("Admin RBAC: email spoofing blocked, verified admin allowed, normal user denied admin ops", async () => {
  const spoofedDb = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const ts = new Date(Date.now() - 2000);

  const jobPayload = {
    examName: "CET 2025",
    examYear: "2025",
    paperShift: "Shift 1",
    source: "RSSB Official",
    inputType: "PDF",
    status: "QUEUED",
    extractedCount: 0,
    progressPct: 10,
    stageMessage: "कतार में",
    paperHash: "sha256_cet_2025",
    attemptCount: 1,
    failureLog: "",
    localStagingId: "stg_1",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  // Spoofed unverified email & normal user rejected
  await assertFails(spoofedDb.collection("ai_exam_jobs").doc("job_1").set(jobPayload));
  await assertFails(aliceDb.collection("ai_exam_jobs").doc("job_1").set(jobPayload));

  // Verified admin succeeds & updates progress
  await assertSucceeds(adminDb.collection("ai_exam_jobs").doc("job_1").set(jobPayload));
  await assertSucceeds(
    adminDb.collection("ai_exam_jobs").doc("job_1").update({
      status: "PROCESSING",
      progressPct: 45,
      stageMessage: "Gemini विश्लेषण जारी",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Blueprint versioning in ai_pattern_blueprints: normal user denied, admin allowed
  const bpPayload = {
    version: 1,
    examName: "CET",
    examYear: "2025",
    status: "PENDING",
    directFactualPct: 50,
    statementBasedPct: 20,
    assertionReasonPct: 10,
    matchFollowingPct: 10,
    chronologicalPct: 10,
    easyPct: 30,
    mediumPct: 50,
    hardPct: 20,
    difficultySummary: "मध्यम",
    trapPatterns: "तिथि भ्रम",
    topicWeightage: "इतिहास 40%",
    repeatedConcepts: "मेवाड़",
    confidenceLevel: "उच्च",
    sourcePaper: "CET 2025",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(aliceDb.collection("ai_pattern_blueprints").doc("bp_1").set(bpPayload));
  await assertSucceeds(adminDb.collection("ai_pattern_blueprints").doc("bp_1").set(bpPayload));

  // Uncertain extracted MCQ allowed in ai_review_queue (correctIndex = -1) with pageRef,
  // but CANNOT be published directly to published_content without valid 0..3 answer!
  await assertSucceeds(
    adminDb.collection("ai_review_queue").doc("rev_u1").set({
      itemType: "EXTRACTED_MCQ",
      status: "PENDING",
      subjectId: "itihas",
      topicHi: "मेवाड़",
      uncertain: true,
      questionHi: "हल्दीघाटी का युद्ध कब लड़ा गया?",
      optionsHi: ["1576", "1577", "1578", "1580"],
      correctIndex: -1,
      explanationHi: "सत्यापन आवश्यक",
      examSource: "CET 2025",
      questionType: "Direct",
      pageRef: "पृष्ठ 2",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    adminDb.collection("published_content").doc("pub_bad_mcq").set({
      contentType: "MCQ",
      subjectId: "itihas",
      topicHi: "मेवाड़",
      status: "APPROVED",
      source: "ai_exam_brain",
      isAutoAddedFromExam: false,
      isAiGenerated: false,
      isCurrentAffairs: false,
      questionHi: "हल्दीघाटी का युद्ध कब लड़ा गया?",
      optionsHi: ["1576", "1577", "1578", "1580"],
      correctIndex: -1,
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin publishes approved content
  await assertSucceeds(
    adminDb.collection("published_content").doc("pub_1").set({
      contentType: "NOTE",
      subjectId: "bhugol",
      topicHi: "नए जिले",
      status: "APPROVED",
      source: "ai_exam_brain",
      isAutoAddedFromExam: true,
      isAiGenerated: false,
      isCurrentAffairs: false,
      titleHi: "राजस्थान के 7 संभाग",
      contentHi: "वर्तमान में 7 संभाग और 41 जिले हैं।",
      examSource: "CET 2025",
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Normal signed-in user can query APPROVED published_content, cannot query unfiltered or write
  await assertSucceeds(aliceDb.collection("published_content").where("status", "==", "APPROVED").get());
  await assertFails(aliceDb.collection("published_content").get());
  await assertFails(aliceDb.collection("published_content").doc("pub_1").delete());

  // Persistent Admin Import Jobs: normal user denied read/write/list, verified admin allowed
  const importJobPayload = {
    filename: "mcq_classified.json",
    fileSizeBytes: 8400123,
    sha256Checksum: "abc123def456",
    importType: "MCQS",
    totalRecords: 6750,
    processedRecords: 0,
    importedCount: 0,
    failedCount: 0,
    skippedDuplicates: 0,
    currentBatch: 0,
    totalBatches: 17,
    replaceCollection: false,
    status: "READY",
    errorSummary: "",
    createdBy: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  };

  await assertFails(aliceDb.collection("admin_import_jobs").doc("imp_1").set(importJobPayload));
  await assertFails(aliceDb.collection("admin_import_jobs").get());
  await assertFails(spoofedDb.collection("admin_import_jobs").doc("imp_1").set(importJobPayload));
  await assertSucceeds(adminDb.collection("admin_import_jobs").doc("imp_1").set(importJobPayload));
  await assertSucceeds(adminDb.collection("admin_import_jobs").get());

  // Admin can update progress on admin_import_jobs, cannot mutate createdBy/createdAt
  await assertSucceeds(
    adminDb.collection("admin_import_jobs").doc("imp_1").update({
      processedRecords: 400,
      importedCount: 398,
      skippedDuplicates: 2,
      currentBatch: 1,
      status: "PROCESSING",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    adminDb.collection("admin_import_jobs").doc("imp_1").update({
      createdBy: ALICE_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Admin audit logs: admin can create/list, normal user denied, nobody can update/delete
  const logPayload = {
    actorUid: ADMIN_UID,
    actorEmail: ADMIN_EMAIL,
    action: "BULK_JSON_IMPORT",
    targetCollection: "MCQS",
    details: "Imported 6750 MCQs",
    createdAt: ts,
  };
  await assertFails(aliceDb.collection("admin_audit_logs").doc("log_1").set(logPayload));
  await assertFails(aliceDb.collection("admin_audit_logs").get());
  await assertSucceeds(adminDb.collection("admin_audit_logs").doc("log_1").set(logPayload));
  await assertFails(adminDb.collection("admin_audit_logs").doc("log_1").delete());
});

