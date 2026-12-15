# Viva – Spoken check-ins for students

Product and technical spec for a Kotlin Multiplatform Contest 2026 entry.
Submission deadline: **December 7, 2026, 23:59 CET** (December 8, 05:59 Vietnam time). Target finish: December 6.

---

## 1. What the app does

A teacher publishes a topic. A student explains that topic out loud for up to 4 minutes, like an oral check in class. The app transcribes the explanation, checks it against a short list of key points the teacher approved, checks any analogy the student used, and asks one follow-up question aimed at the weakest part of the explanation. The teacher sees, per topic, which key points and which misconceptions are most common across the class.

Why it exists: students can repeat definitions from memory without understanding them. Explaining a topic aloud, in their own words and with their own analogies, exposes gaps that multiple-choice drills hide. Teachers cannot listen to 40 students one by one; the app does the first pass and shows the teacher where the class is weak.

### Roles

| Role | Main device | Does |
|---|---|---|
| Teacher | Desktop (macOS/Windows/Linux) | Creates a class, creates topics, approves key points, reads the class summary, overrides verdicts |
| Student | iPhone, Android phone, or desktop | Joins a class, records explanations, reads feedback, answers follow-up questions |

Both roles run on every platform from the same Compose UI. The teacher screens are designed for wide windows; the student screens are designed for phones but must also work on desktop, because desktop is the platform contest judges are most likely to run.

### Languages

UI, code, README and all repository docs are in English (contest rule). Topics can be in English or Vietnamese; feedback is written in the topic's language. The demo video uses English topics.

---

## 2. User flows

### 2.1 Teacher: create a topic

1. Teacher clicks **New topic**, enters a title, picks the language (EN/VI), and pastes the source text (their own lecture notes or a transcript of their explanation).
2. Teacher clicks **Extract key points**. Server returns 5–8 key points, each with up to 2 common student mistakes.
3. Teacher edits the list: change wording, delete, add, reorder. Each point shows a warning if it contains vague words that cannot be checked from a transcript (see 5.4).
4. Teacher sets the time limit (default 240 s, warning at 180 s) and selects the mode: **Student chooses** or **Random draw**.
5. Teacher clicks **Publish**. Students in the class now see the topic.

### 2.2 Student: explain a topic

1. Student joins a class with a 6-character join code and a display name (no passwords; see 9).
2. Student sees the topic list (or draws a random topic in Random mode). The student sees only the title and time limit, never the key points.
3. Intro screen: title, time limit, one tip: "Use an example or an analogy from everyday life."
4. Recording screen: large timer counting down, level meter, Stop button. At 180 s the timer turns amber with a short vibration/sound. At 240 s recording stops automatically. Recordings under 20 s are rejected with a message.
5. Processing screen with steps: Uploading → Transcribing → Checking. Client polls every 2 s.
6. Result screen (see 6.2): score, one card per key point, analogy card if any, transcript tab.
7. Follow-up screen: one question, record up to 60 s, see a short verdict.

### 2.3 Teacher: review the class

1. Topic dashboard: table of students × key points, each cell colored by verdict.
2. Above the table: the 3 most-missed key points ("26/40 missed: the system must be closed") and the most common analogy problems / misconceptions.
3. Clicking a cell opens that attempt: transcript, audio playback from the evidence timestamp, the AI verdict, and an override control (verdict + optional note).

---

## 3. Architecture

```
viva/
├── shared/        KMP library: android, iosArm64, iosSimulatorArm64, jvm
│                  models, scoring, evidence validation, key-point lint,
│                  API client (Ktor client), demo fixtures loader
├── composeApp/    Compose Multiplatform app: android, ios, desktop (jvm)
│                  all screens, view models, navigation,
│                  platform audio recorder/player implementations
├── iosApp/        Xcode wrapper project for the iOS app
└── server/        Ktor server (JVM), depends on :shared
                   REST routes, SQLite storage, Whisper + Claude clients, mock mode
```

Generate the skeleton with the official Kotlin Multiplatform wizard (kmp.jetbrains.com) with targets Android, iOS (shared UI), Desktop and Server. Use the latest stable versions the wizard produces; do not pin older versions.

The `jvm` target of `:shared` is used by both the desktop app and the server, so request/response models are written once and used on both sides of the network.

### 3.1 Libraries

| Purpose | Library |
|---|---|
| UI | Compose Multiplatform |
| View models, navigation | JetBrains multiplatform builds of androidx lifecycle-viewmodel and navigation-compose |
| HTTP client | Ktor client (OkHttp engine on Android/JVM, Darwin engine on iOS) |
| Serialization | kotlinx.serialization (JSON) |
| Coroutines | kotlinx.coroutines |
| Server | Ktor server (Netty), content negotiation, status pages, call logging |
| Server storage | SQLite via JDBC with a thin repository layer (Exposed is acceptable) |
| Settings on client | multiplatform-settings (server URL, joined class, student id) |
| Lint | ktlint (official Kotlin style) + detekt |
| Tests | kotlin.test in commonTest; Ktor testApplication for server routes |

Dependency injection: plain constructor injection with one `AppContainer` per platform. No DI framework.

### 3.2 Platform-specific code

Rule: define an interface in `commonMain`, implement it per platform, and use `expect fun` only for the factory that creates the implementation.

| Interface | Android | iOS | Desktop (JVM) |
|---|---|---|---|
| `AudioRecorder` | `AudioRecord` writing 16 kHz mono 16-bit PCM WAV | `AVAudioRecorder` with Linear PCM, 16 kHz mono, WAV container | `javax.sound.sampled.TargetDataLine` writing WAV |
| `AudioPlayer` (play from ms to ms) | `MediaPlayer` | `AVAudioPlayer` | `javax.sound.sampled.Clip` |
| `MicPermission` | `RECORD_AUDIO` runtime request | `AVAudioSession.requestRecordPermission`, `NSMicrophoneUsageDescription` in Info.plist | No-op; packaged macOS app needs `NSMicrophoneUsageDescription` in the jpackage Info.plist |
| `AppDirs` (cache dir for recordings) | `context.cacheDir` | `NSCachesDirectory` | `System.getProperty("java.io.tmpdir")/viva` |

**Audio format is WAV, 16 kHz, mono, 16-bit on every platform.** A 4-minute recording is about 7.7 MB and a 60-second follow-up about 1.9 MB, both under the 25 MB Whisper upload limit. Using WAV everywhere means the teacher's desktop can play any student's recording with `javax.sound` and the server never needs to transcode.

```kotlin
interface AudioRecorder {
    val levels: Flow<Float>                 // 0f..1f, for the level meter
    suspend fun start(outputPath: String)
    suspend fun stop(): Recording           // path + durationMs
    fun cancel()
}

interface AudioPlayer {
    suspend fun load(path: String)
    fun play(fromMs: Long, toMs: Long? = null)
    fun stop()
    val positionMs: StateFlow<Long>
}

expect fun createAudioRecorder(context: PlatformContext): AudioRecorder
expect fun createAudioPlayer(context: PlatformContext): AudioPlayer
```

### 3.3 Server processing pipeline

All processing runs inside the server process. Use a `Channel`-based worker with 2 concurrent coroutines; no external queue.

```
POST /attempts (WAV)
  → status UPLOADED, save file
  → TRANSCRIBING: Groq Whisper → Transcript (segments + low-confidence flags)
  → GRADING: Claude → raw review JSON
  → validate evidence quotes against transcript (shared code, 5.2)
  → compute score (shared code, 5.1)
  → generate follow-up question (Claude)
  → status DONE
any failure → status FAILED with a user-readable message
```

On HTTP 429 from either provider: retry with exponential backoff (2 s, 4 s, 8 s), then fail.

### 3.4 AI providers

| Step | Provider | Notes |
|---|---|---|
| Transcription | Groq, model `whisper-large-v3` | `POST https://api.groq.com/openai/v1/audio/transcriptions`, multipart: `file`, `model`, `language` (`en`/`vi`), `response_format=verbose_json`. Use segment `start`, `end`, `text`, `avg_logprob`, `no_speech_prob` |
| Grading, key-point extraction, follow-up | Claude (Anthropic API, official Java SDK) | Messages API with structured outputs (`output_config.format` with a JSON schema); effort `high` for grading, `medium` for the follow-up question. Current Claude models reject `temperature`, so effort replaces "temperature 0" |

A segment is **low-confidence** when `avg_logprob < -1.0` or `no_speech_prob > 0.5`. Make both thresholds constants in shared code.

Model names change often, so they are read from environment variables, never hardcoded.

### 3.5 Configuration

Server environment variables:

| Variable | Default | Meaning |
|---|---|---|
| `AI_MODE` | `mock` | `live` calls Groq/Claude; `mock` returns fixtures so the server runs with no keys |
| `GROQ_API_KEY` | – | required in `live` |
| `ANTHROPIC_API_KEY` | – | required in `live` |
| `CLAUDE_MODEL` | – | required in `live`; a current Claude model id, e.g. `claude-opus-5-5` |
| `CLAUDE_INPUT_USD_PER_MTOK`, `CLAUDE_OUTPUT_USD_PER_MTOK` | – | required in `live`; price of `CLAUDE_MODEL` per million tokens, to count tutor spending |
| `TUTOR_DAILY_USD` | `1` | tutor spending allowed per student per UTC day |
| `WHISPER_MODEL` | `whisper-large-v3` | |
| `PORT` | `8080` | |
| `DATA_DIR` | `./data` | SQLite file and audio files |

Client: server URL editable in Settings. Defaults: `http://10.0.2.2:8080` on the Android emulator, `http://localhost:8080` on the iOS simulator and desktop.

API keys exist only on the server. The apps never see them.

---

## 4. Data model (`shared/commonMain`)

All classes are `@Serializable`. IDs are UUID strings generated on the server.

```kotlin
enum class Language { EN, VI }
enum class TopicMode { STUDENT_CHOOSES, RANDOM_DRAW }
enum class TopicStatus { DRAFT, PUBLISHED }

data class Classroom(val id: String, val name: String, val joinCode: String)
data class Student(val id: String, val classId: String, val displayName: String)

data class KeyPoint(
    val id: String,
    val statement: String,                 // one checkable claim
    val commonMistakes: List<String> = emptyList(),  // max 2
)

data class OutlineSection(
    val id: String,
    val heading: String,
    val prompts: List<String> = emptyList(),  // what to cover, never the answer
    val cues: List<String> = emptyList(),     // words that show the student reached this part
)

data class Topic(
    val id: String,
    val classId: String,
    val title: String,
    val language: Language,
    val sourceText: String,
    val keyPoints: List<KeyPoint>,
    val outline: List<OutlineSection> = emptyList(),  // shown to the student while recording
    val timeLimitSec: Int = 240,
    val warnAtSec: Int = 180,
    val mode: TopicMode = TopicMode.STUDENT_CHOOSES,
    val status: TopicStatus = TopicStatus.DRAFT,
)

data class Segment(
    val id: String,                        // "s0", "s1", ...
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val lowConfidence: Boolean,
)
data class Transcript(val segments: List<Segment>)

enum class Verdict { COVERED, PARTIAL, MISSING, INCORRECT, NEEDS_REVIEW }

data class Evidence(val segmentId: String, val quote: String, val startMs: Long)

data class PointResult(
    val keyPointId: String,
    val verdict: Verdict,
    val evidence: List<Evidence>,
    val feedback: String,                  // 1–2 sentences, addressed to the student
    val evidenceRejected: Boolean = false, // set by validation, see 5.2
    val teacherOverride: Verdict? = null,
    val teacherNote: String? = null,
)

data class Mapping(
    val analogyElement: String,            // "water pressure"
    val conceptElement: String,            // "voltage"
    val correct: Boolean,
    val note: String? = null,
)

data class AnalogyCheck(
    val quote: String,
    val segmentId: String,
    val startMs: Long,
    val mappings: List<Mapping>,
    val breaksDownAt: String?,             // where the analogy stops matching
    val breakMatters: Boolean,             // does the break affect this topic?
    val revealedMisconception: String?,
)

data class Review(
    val pointResults: List<PointResult>,
    val analogies: List<AnalogyCheck>,
    val summary: String,                   // 1–2 sentences
    val scorePercent: Int,                 // computed by shared code, never by the AI
)

enum class FollowUpVerdict { RESOLVED, PARTLY_RESOLVED, NOT_RESOLVED }

data class FollowUp(
    val question: String,
    val targetKeyPointId: String?,
    val targetAnalogyIndex: Int?,
    val answerTranscript: Transcript? = null,
    val answerVerdict: FollowUpVerdict? = null,
    val answerFeedback: String? = null,
)

enum class AttemptStatus { UPLOADED, TRANSCRIBING, GRADING, DONE, FAILED }

data class Attempt(
    val id: String,
    val topicId: String,
    val studentId: String,
    val durationMs: Long,
    val status: AttemptStatus,
    val errorMessage: String? = null,
    val transcript: Transcript? = null,
    val review: Review? = null,
    val followUp: FollowUp? = null,
    val createdAt: Long,
)

data class PointStat(val keyPointId: String, val covered: Int, val partial: Int, val missing: Int, val incorrect: Int)
data class MisconceptionStat(val text: String, val count: Int, val exampleAttemptId: String, val otherWordings: List<String> = emptyList())

data class TopicSummary(
    val topicId: String,
    val attemptCount: Int,
    val pointStats: List<PointStat>,
    val misconceptions: List<MisconceptionStat>,
    val matrix: List<StudentRow>,          // one row per student, latest attempt
)
data class StudentRow(val studentId: String, val displayName: String, val attemptId: String, val verdicts: Map<String, Verdict>)

// Added to TopicSummary as `agreement: Agreement?` (5.6) and `analogies: List<ClassAnalogy>` (5.7)
data class ClassAnalogy(val attemptId: String, val studentId: String, val displayName: String, val analogy: AnalogyCheck)
data class VerdictPair(val ai: Verdict, val teacher: Verdict, val count: Int)
data class Agreement(val checked: Int, val agreed: Int, val kappa: Double?, val disagreements: List<VerdictPair>)
```

---

## 5. Shared logic (`shared/commonMain`, fully unit-tested)

This is where most of the non-UI logic lives. Every function here has tests in `commonTest`.

### 5.1 Score

- COVERED = 1, PARTIAL = 0.5, MISSING = 0, INCORRECT = 0.
- NEEDS_REVIEW is excluded from both numerator and denominator until the teacher resolves it.
- A teacher override replaces the AI verdict.
- `scorePercent = round(100 × sum / count)`; 0 points counted → 0.
- Analogies never change the score.

### 5.2 Evidence validation (protection against invented quotes)

Run after every grading call, before saving.

1. Normalize text: lowercase, remove punctuation, collapse whitespace. (Assume NFC input; both providers return NFC.)
2. For each `Evidence`, the segment with `segmentId` must exist. The normalized quote must be a substring of the normalized segment text, or at least 80% of the quote's tokens must appear in order inside that segment (or the segment plus its next neighbour, since a sentence can cross a segment boundary).
3. If no evidence of a COVERED/PARTIAL/INCORRECT verdict survives: change the verdict to MISSING and set `evidenceRejected = true`.
4. If an INCORRECT verdict's surviving evidence is all from low-confidence segments: change it to NEEDS_REVIEW.
5. Overwrite each evidence `startMs` with the segment's real `startMs` (do not trust times from the model).

### 5.3 Class summary

Build `TopicSummary` from the latest attempt per student. Misconceptions come from `AnalogyCheck.revealedMisconception` and from INCORRECT feedback. Similar wordings are grouped without AI (`groupSimilarTexts`):

- Content words: normalized tokens (5.2) without common EN/VI function words; ASCII words of 4+ letters lose one ending of `ing`, `ed`, `es`, `s` when at least 2 letters remain ("uses", "used" → "us").
- Two wordings are similar when the Jaccard similarity of their content words is ≥ 0.5 and both or neither contain a negation (not, no, never, isn't…, không, chẳng, chưa), so "current is used up" never joins "current is not used up".
- Wordings are taken most frequent first and joined to the first group whose leading wording is similar. The leading wording is `text`, the others are `otherWordings`; `count` is the number of distinct attempts in the group.

### 5.4 Key-point lint

Flag key points that cannot be checked from a transcript. A point gets a warning when it contains any of these words (case-insensitive, word match):

- EN: understand, understands, appreciate, deeply, clearly, well, feel, grasp
- VI: hiểu, cảm nhận, sâu sắc, rõ ràng, nắm được, nắm vững, thấm

Warning text: "This point may be hard to check from a spoken answer. Rewrite it as a fact the student should state."

Also warn when a point is longer than 30 words (probably two points) and when the topic has fewer than 3 or more than 10 points.

### 5.5 Timestamp formatting and playback window

`formatMs(73_400) == "01:13"`. Playback for an evidence quote starts 1 s before `startMs` and stops at the segment end plus 1 s.

### 5.6 Agreement between the AI and the teacher

Measures how far the teacher can trust the AI, from the teacher's own checks.

- A point is **checked** when the teacher picked a verdict for it, including the same verdict as the AI. "Not checked" (no override) is not counted.
- Points the AI marked NEEDS_REVIEW, and teacher verdicts of NEEDS_REVIEW, are not counted.
- Counted over every graded attempt of the topic, not only the latest per student.
- `agreed / checked` as a percentage, Cohen's kappa over COVERED, PARTIAL, MISSING, INCORRECT (`null` when the expected agreement is 1), and the AI → teacher changes grouped and sorted by count.
- Kappa is shown with two decimals and a Landis–Koch band: < 0 poor, ≤ 0.20 slight, ≤ 0.40 fair, ≤ 0.60 moderate, ≤ 0.80 substantial, else almost perfect.

### 5.7 Analogies across the class

`TopicSummary.analogies` lists every analogy of the latest attempts with the student's name. An analogy **holds up** when every mapping is correct, its break does not matter for the topic and it reveals no misconception. Holding ones come first, then by student name. The teacher can reuse them in class; the others show where the idea breaks.

### 5.8 Progress since the previous try

`previousAttempt` is the student's latest earlier graded attempt at the same topic. `progressSince(previous, current)` compares each key point by its credit (5.1, overrides included): higher → BETTER, lower → WORSE, equal and full → KEPT, equal otherwise → STILL_TO_FIX. Points missing from the previous review or NEEDS_REVIEW in either are left out. Point numbers follow topic order, like the result cards.

In demo mode the second and later tries at a topic get `DemoTopic.retryReview()`: the follow-up's target point (or the first point not covered) is one step better, so the comparison has something to show.

### 5.9 Self-check before the result

While the attempt is being checked, the student guesses how much they explained correctly: almost none (0–20 %), some (20–40), about half (40–60), most (60–80), almost all (80–100). The result waits until the student guesses or skips. `calibrate(estimate, score)` gives OVERESTIMATED when the score is more than 10 points below the range, UNDERESTIMATED when more than 10 above, else ON_TARGET. The guess stays on the device (settings, by attempt id) and is forgotten when the student leaves the class. It never changes the score.

---

## 6. Screens

### 6.1 Common

- Welcome: "I'm a teacher" / "I'm a student" / "Try the demo (no server needed)".
- Settings: server URL, reset local data.

### 6.2 Student

| Screen | Content |
|---|---|
| Join class | Join code field, display name field |
| Topics | List of published topics with best score so far; Random draw button when the topic mode is RANDOM_DRAW |
| Intro | Title, time limit, tip, Start button, mic permission request if needed |
| Recording | Countdown timer (amber at warning), level meter, Stop, Cancel. When the topic has an outline: the outline (heading + prompts per part) with the part being explained highlighted in yellow. Every few seconds the newest audio is transcribed (`/topics/{id}/live-transcript`) and shared code (`OutlineTracker`) moves the cursor by matching each part's cue words; the student can also tap a part. The outline only guides the student; the full recording is graded as before |
| Processing | 3 steps with spinner/check marks; error state with Retry. Below: the self-check guess (5.9), with "Skip and see my result" once grading is done |
| Result | Score ring; summary sentence; key-point cards sorted INCORRECT, PARTIAL, MISSING, NEEDS_REVIEW, COVERED; each card shows verdict, feedback, and a play button per evidence quote. Analogy card: the quote, a mapping table (analogy → concept, ✓/✗), where it breaks down. Transcript tab with low-confidence segments shown in a lighter color. Button: Answer follow-up. **Ask AI** (whole result) and **Ask about this** (per card) open a written chat with the AI tutor, limited to `TUTOR_DAILY_USD` per student per day. At the end of the feedback tab, "Was your result fair?" with Yes / Partly / No opens the feedback screen; the tutor chat has a Feedback action once the tutor has answered. Feedback screen: the rating, optional text (up to 2,000 characters) and an optional voice note (1 to 60 s, WAV as in 3.2; transcribed with Whisper in `live` mode only). Above the cards: the guess against the score (5.9) and "Since your last try" with the score before and now and the points that got better, slipped or still need work (5.8); cards carry "Better/Worse than last time" |
| Follow-up | Question, record up to 60 s, verdict + feedback |
| History | Past attempts per topic with scores |

Note: the result screen does not show the key-point statements for points that are MISSING, so the student cannot simply read the answer and repeat it. It shows the feedback ("You did not say when momentum is conserved"), not the full statement. COVERED and PARTIAL cards may show the statement.

### 6.3 Teacher

| Screen | Content |
|---|---|
| Create class | Class name → shows the join code |
| Topics | List with status, attempt count, average score |
| Topic editor | Title, language, source text area, Extract key points, editable list (edit text, delete, add, drag to reorder, common mistakes), lint warnings inline, time limit, mode, Save draft, Publish |
| Topic dashboard | Top: most-missed points and top misconceptions (with their other wordings). Then the class's analogies, the ones that hold up first (5.7). Main: student × key-point matrix with colored cells. Click a cell → attempt detail. Bottom: "The AI and you" card with agreement %, kappa and the most frequent disagreements (5.6). Then "Student feedback": per subject (grading, tutor) the yes / partly / no counts over each student's latest feedback per attempt, and the newest 20 entries with text, voice transcript and, for the tutor, the last question and answer |
| Attempt detail | Transcript with evidence highlights, playback, AI verdict per point, teacher verdict ("Not checked" or a verdict, also when it matches the AI) + note, analogy checks, follow-up question and answer |

---

## 7. REST API (`server`)

JSON bodies use the shared models. All routes under `/api/v1`.

| Method | Path | Body / params | Returns |
|---|---|---|---|
| POST | `/classes` | `{name}` | `Classroom` |
| POST | `/classes/join` | `{joinCode, displayName}` | `Student` |
| GET | `/classes/{classId}/topics` | `?status=PUBLISHED` | `List<Topic>` (key points stripped for student calls, see 9) |
| POST | `/topics/extract-key-points` | `{sourceText, language}` | `List<KeyPoint>` |
| POST | `/topics` | `Topic` without id | `Topic` |
| PUT | `/topics/{id}` | `Topic` | `Topic` |
| POST | `/topics/{id}/publish` | – | `Topic` |
| GET | `/topics/{id}/summary` | – | `TopicSummary` |
| POST | `/attempts` | multipart: `topicId`, `studentId`, `audio` (WAV) | `Attempt` (status UPLOADED) |
| POST | `/topics/{id}/live-transcript` | multipart: `startMs`, `audio` (WAV, ≤ 30 s) | `{text}`; nothing stored. Mock mode returns the cue words of the outline part at `startMs` (one part per 20 s) |
| GET | `/attempts/{id}` | – | `Attempt` |
| GET | `/attempts/{id}/audio` | – | WAV bytes |
| POST | `/attempts/{id}/follow-up` | multipart: `audio` (WAV, ≤ 60 s) | `Attempt` (follow-up processed synchronously, ≤ 15 s) |
| POST | `/attempts/{id}/ask` | `{studentId, question, history, keyPointId?}` | `{answer}` from the AI tutor; 404 for another student, 429 once the student's daily tutor allowance is used |
| POST | `/attempts/{id}/feedback` | multipart: `feedback` (JSON `{studentId, subject, rating, text}`), optional `audio` (WAV, 1 to 60 s) | `StudentFeedback`; 404 for another student |
| GET | `/topics/{id}/feedback` | – (teacher token) | `List<FeedbackEntry>`, newest first |
| PATCH | `/attempts/{id}/points/{keyPointId}` | `{verdict, note}` | `Attempt` (score recomputed) |
| GET | `/students/{id}/attempts` | – | `List<Attempt>` |
| GET | `/health` | – | `{status, aiMode}` |

Validation: reject audio over 25 MB, under 20 s, or over `timeLimitSec + 5` s (follow-up: over 65 s) with HTTP 400 and a readable message.

---

## 8. Prompts

Store prompts as text resources in `server/src/main/resources/prompts/`. Placeholders in `{braces}`. Each call also sends a `responseSchema` matching the expected JSON.

### 8.1 Key-point extraction (`extract_key_points.txt`)

```
You help a teacher turn lecture notes into a checklist for grading a student's spoken explanation.

Read the source text and write 5 to 8 key points.
Each key point must be ONE factual claim that a listener can check with yes/no from a transcript
("The student said that momentum is conserved only when the net external force is zero").
Do not use evaluative words such as understand, deeply, clearly, appreciate.
For each key point, list up to 2 common mistakes students make about it.
Write in the same language as the source text ({language}).

Source text:
"""
{sourceText}
"""

Return JSON: {"keyPoints": [{"statement": "...", "commonMistakes": ["..."]}]}
```

### 8.2 Grading (`grade_explanation.txt`)

```
You grade a student's spoken explanation against a checklist approved by the teacher.
The explanation was transcribed by speech recognition, so it is informal and may contain errors.

Topic: {title}
Language for feedback: {language}

Key points:
{keyPoints}        // lines like: [k1] statement | common mistakes: a; b

Transcript:
{segments}         // lines like: [s3 01:12-01:20] text   (add " [low-confidence]" when flagged)

Rules:
1. Judge each key point on its own. Verdicts:
   COVERED   – the student stated it correctly, in any wording.
   PARTIAL   – the student mentioned it but left out a required part or stayed vague.
   MISSING   – the student did not mention it.
   INCORRECT – the student said something that contradicts the key point or the science.
2. For COVERED, PARTIAL and INCORRECT, quote the student's exact words from the transcript
   and give the segment id. If you cannot quote it, the verdict is MISSING.
3. Accept paraphrases, everyday examples, informal speech and mixing Vietnamese with English.
4. Do not judge fluency, grammar, accent, filler words or speaking speed.
5. Segments marked [low-confidence] may be transcription errors. Do not mark a point INCORRECT
   only because of a low-confidence segment.
6. Analogies: if the student compares the concept to something else to explain it
   ("current is like water in a pipe"), add one entry per analogy. List each pair
   (analogy element -> concept element) and whether it is correct. Say where the analogy stops
   matching the concept and whether that matters for this topic. If the analogy shows a
   misconception (for example treating temperature as an amount of heat), name it.
   Do not praise analogies. Only check the mapping. If there is no analogy, return an empty list.
7. Feedback: 1 or 2 sentences per key point, addressing the student as "you", in {language}.
   Say concretely what was missing or wrong. For MISSING points, describe what is missing
   without stating the full answer.
8. Summary: 1 or 2 sentences about the strongest and weakest part of the explanation.
9. Do not compute a score.
```

Response schema: `{pointResults: [{keyPointId, verdict, evidence: [{segmentId, quote}], feedback}], analogies: [{quote, segmentId, mappings: [{analogyElement, conceptElement, correct, note}], breaksDownAt, breakMatters, revealedMisconception}], summary}`.

### 8.3 Follow-up question (`follow_up_question.txt`)

```
A student explained "{title}". Here is the grading result:
{reviewJson}

Choose ONE target, in this order of priority:
1. an INCORRECT key point,
2. an analogy whose break matters for this topic,
3. a PARTIAL key point,
4. a MISSING key point.

Write ONE question in {language} that the student can answer aloud in 30 to 60 seconds.
The question must make the student apply the idea (a what-if, a limit case, a counterexample),
so that repeating the lesson word for word is not enough.
If the target is an analogy, ask about the exact point where the analogy breaks.

Return JSON: {"question": "...", "targetKeyPointId": "k2" | null, "targetAnalogyIndex": 0 | null}
```

### 8.4 Follow-up grading (`grade_follow_up.txt`)

```
Question: {question}
What the question targets: {targetDescription}
Student's answer (transcript): {segments}

Did the answer fix the weakness the question targets?
RESOLVED, PARTLY_RESOLVED or NOT_RESOLVED, plus 1 or 2 sentences of feedback in {language},
addressing the student as "you". Quote the student when you refer to what they said.
```

### 8.5 Mock mode

In `AI_MODE=mock` the server returns fixtures from `server/src/main/resources/fixtures/` after a 1.5 s delay per step, regardless of input audio: one transcript, one review with one INCORRECT point, one PARTIAL point and one broken analogy, and one follow-up question. This lets anyone run the full flow without API keys.

---

## 9. Security and privacy (contest scope)

- No passwords. A student is identified by the id returned from `/classes/join`, stored in local settings. A teacher is identified by a `teacherToken` returned from `POST /classes` and sent as a header on teacher routes. State this limitation in the README.
- Student-facing topic responses must not include `keyPoints` or `sourceText`. Use a separate DTO `TopicForStudent(id, title, language, timeLimitSec, warnAtSec, mode)`.
- API keys live only in server environment variables; never commit them. Add `.env` to `.gitignore` and provide `.env.example`.
- README note: recordings and transcripts are sent to Groq and Anthropic in live mode, so the demo uses the author's own voice, not real students.

---

## 10. Demo mode (no server)

Judges may not run a server. The Welcome screen offers **Try the demo**, which runs entirely inside the app on every platform:

- Bundled in `composeApp/src/commonMain/composeResources/files/demo/`:
  - 4 English topics: "Electric resistance", "Conservation of momentum", "Logic 2.1 - If-then and the contrapositive" and "Data 1 - Percentages: the basics".
  - For each topic, 1 sample recording (WAV, author's voice) with a precomputed `Transcript`, `Review` and `FollowUp`. The "Electric resistance" sample includes the "resistance is like a dam" analogy so the analogy card shows a broken mapping.
  - A precomputed `TopicSummary` with 12 fake students for the teacher dashboard.
- In demo mode, the student can still record; the recording is played back but the result shown is the precomputed one, with a banner: "Demo mode: showing a prepared result. Connect a server for live grading."
- A `DemoRepository` implements the same `VivaRepository` interface as the network repository, so screens do not know which one they use.

The author records the sample WAV files. Everything else in demo mode is generated in code.

---

## 11. Code quality requirements (20% of the contest score)

- Kotlin official code style; ktlint and detekt pass with zero warnings. Do not suppress rules without a comment explaining why.
- `./gradlew check` runs lint and all tests.
- GitHub Actions:
  - `ubuntu-latest`: `./gradlew check :server:test :composeApp:assembleDebug :composeApp:packageDistributionForCurrentOS`
  - `macos-latest`: `./gradlew :composeApp:compileKotlinIosSimulatorArm64` (or link the debug framework)
- Tests in `shared/commonTest` for: scoring, evidence validation (substring, 80% token match, cross-segment, rejection, low-confidence downgrade), key-point lint, summary building, timestamp formatting, JSON parsing of fixture responses.
- Server route tests with `testApplication` in mock mode.
- No business logic in composables. Screens observe a `StateFlow<UiState>` from a view model.
- Target: at least 80% of Kotlin lines in common source sets. Add a script `scripts/code-share.sh` that counts lines per source set (with `cloc` or `find | wc -l`) and paste the table into the README.

---

## 12. README requirements

The contest requires clear install instructions for every target. README sections:

1. One-paragraph description and a GIF of the student flow.
2. Screenshots: iOS student result, desktop teacher dashboard, Android recording.
3. **Quick try (2 minutes)**: run the desktop app, choose Try the demo. `./gradlew :composeApp:run`.
4. Run each target: Android (Android Studio or `./gradlew :composeApp:installDebug`), iOS (open `iosApp/iosApp.xcodeproj` in Xcode, pick an iOS simulator, Run), Desktop.
5. Run the server: mock mode with no keys (`./gradlew :server:run`), live mode with `.env` (`GROQ_API_KEY`, `ANTHROPIC_API_KEY`, `CLAUDE_MODEL`, `AI_MODE=live`). Where to get each key.
6. How it works: architecture diagram, what is shared, the platform-specific table from 3.2, the code-sharing table from 11.
7. How grading stays honest: evidence quotes, validation, low-confidence handling, teacher override. Include the accuracy test result (AI vs. teacher agreement on 20 recordings).
8. Limitations and future work (no real auth, single server, IELTS-style language practice as a future mode).
9. License (MIT) and link to the screencast.

---

## 13. Milestones

| Milestone | Dates | Done when |
|---|---|---|
| M0 Setup | Nov 16–17 | Wizard skeleton builds on all 4 targets; ktlint, detekt, CI green; shared models compile |
| M1 Student flow | Nov 18–24 | On iOS simulator and desktop: join class → record → server (mock and live) → result screen with key-point cards and evidence playback. Shared logic 5.1, 5.2, 5.5 with tests. Key points for the test topic hand-written in a seed file |
| M2 Teacher flow + Android | Nov 25–Dec 1 | Topic editor with extraction and lint; publish; topic dashboard with matrix and top misses; attempt detail with override. Android recorder/player/permission. Analogy card. Author has run live mode on 10 real recordings (EN + VI) to confirm Whisper + Claude quality |
| M3 Follow-up + demo mode | Dec 2–5 | Follow-up question and answer grading; demo mode on all platforms with bundled samples; empty, loading and error states on every screen |
| M4 Submission | Dec 6–7 | README complete; fresh clone builds on a second machine following only the README; 3–5 min screencast; 300-word essay; LICENSE; submitted on Dec 7 Vietnam time (well before the CET deadline) |

### Cut order if behind schedule

1. Follow-up question (keep the rest of M3).
2. Random draw mode.
3. Android target (iOS + desktop + server still satisfies the 2-platform rule).

Never cut: desktop student flow, demo mode, README. Those decide whether judges can see the app at all.

---

## 14. Out of scope

- Real authentication, multiple teachers per class, school accounts.
- Scoring pronunciation, fluency or grammar.
- Web target.
- Push notifications.
- Deploying the server to a public host (optional after M4 if time remains).
