# TeachBack – spoken check-ins for students

TeachBack asks a student to explain a topic out loud for a few minutes, then shows which of the teacher's
key points they covered, with the student's own words as evidence. Every verdict links to the second
of the recording where it was said. Analogies are checked too ("resistance is like a dam" – where
does that stop being true?), and a follow-up question targets the weakest point so that repeating the
lesson word for word is not enough. The teacher sees a student × key-point matrix of the whole class
and can override any verdict.

A few things help students judge their own understanding, not only get a score:

- **Guess first.** While the recording is checked, the student guesses how much they got right. The
  result shows how close the guess was: explanations often feel more complete than they are.
- **Since your last try.** A second try at a topic shows which points got better, slipped or still
  need work.

And a few help the teacher teach the next lesson:

- **Misconceptions grouped together.** "The resistor uses up the current" and "current is used up
  by a resistor" share their content words, so they count as one without asking the AI, while
  "current is *not* used up" stays apart.
- **Analogies from the class.** Every comparison the students made, the ones that hold up first, to
  reuse in class.
- **The AI and you.** How often the AI agrees with the teacher's own checks.

Built with Kotlin Multiplatform and Compose Multiplatform for **Android, iOS and Desktop**, with a
**Ktor server** that shares its models and grading rules with the apps.

## Demo video

[**Watch the demo (4:44)**](https://youtu.be/LUctPMEvqiE): a real attempt recorded on the iOS simulator
against the hosted server, with the student's own voice, then the teacher's class page. The eight
classmates on the class page are demo students whose answers were generated and then graded live by
Claude like any other attempt.

## Quick try (2 minutes, no server)

```bash
./gradlew :app:desktopApp:run
```

Choose **Try the demo**. Four bundled topics (two physics, one logic, one data analysis) run fully inside
the app: you can record, and the app plays your recording back with a prepared result. The banner
says so. While you record, the topic outline is on screen and the part being explained is
highlighted in yellow; in the demo the cursor follows the prepared transcript. Record the same topic twice to
see *Since your last try*: in the demo, the second try is one step better on the point the follow-up
question asked about.

## Try it with real AI (hosted server)

The apps connect to a hosted server at **https://teachback-e6yv.onrender.com** by default. It runs in live
mode (Groq Whisper + Claude), so nothing needs to be set up and no keys are needed:

1. `./gradlew :app:desktopApp:run` (or any target below).
2. Choose **I'm a student** and enter the join code **PHYS26** (physics) or **DGNL26** (logic and data
   analysis).
3. Pick a topic, explain it out loud, and send the recording.
4. To see the teacher side, go back, choose **I'm a teacher** and open the class with the teacher key
   **demo-teacher-token** (or **dgnl-teacher-token**).

Notes:

- The server is on a free plan. If nobody used it for a while, the first request can take about a
  minute while it wakes up.
- To keep costs bounded, the server allows a fixed number of Claude calls per day
  (`LIVE_DAILY_CLAUDE_CALLS`). After that it answers with the mock fixtures until the next day (UTC).
- On the result screen, **Ask AI** (or **Ask about this** on a card) opens a written chat with a tutor
  that explains the topic and checks the grading against the transcript. Each student can spend up to
  $1 a day on it; shared code reserves the worst case cost before each call, so the limit is never passed.
- Students rate the grading ("Was your result fair?") and the tutor's answers, with text or a voice
  note. The teacher's class results page counts the ratings and lists the comments, so the class can
  see where the AI gets things wrong.
- The free plan has no persistent disk: classes and recordings made on the hosted server are reset
  when it restarts. The two seeded classes always come back.

## Run each target

Requirements: JDK 21 (Gradle downloads it if missing), Android SDK for Android, Xcode for iOS.

| Target | How |
|---|---|
| Desktop | `./gradlew :app:desktopApp:run` |
| Android | Start an emulator in Android Studio, then `./gradlew :app:androidApp:installDebug`, or open the project in Android Studio and run `androidApp` |
| iOS | Open `app/iosApp/iosApp.xcodeproj` in Xcode, pick an iOS simulator, Run |

The apps talk to the hosted server above. To use your own server, open **Settings** on the welcome
screen and enter `http://localhost:8080` (desktop, iOS simulator) or `http://10.0.2.2:8080` (Android
emulator).

## Run the server

**Mock mode** needs no keys. It answers with fixtures after a short delay, so the whole flow works:

```bash
./gradlew :server:run
```

The server seeds two classes:

| Class | Student join code | Teacher key |
|---|---|---|
| Physics 9A (English) | **PHYS26** | **demo-teacher-token** |
| Aptitude test: Logic & Data (12 sub-lessons with outlines) | **DGNL26** | **dgnl-teacher-token** |

**Live mode** transcribes with Groq Whisper and grades with Claude:

```bash
cp .env.example .env   # fill in the keys, set AI_MODE=live
set -a && source .env && set +a && ./gradlew :server:run
```

| Variable | Default | Meaning |
|---|---|---|
| `AI_MODE` | `mock` | `live` calls Groq and Claude |
| `GROQ_API_KEY` | – | Required in live mode. Create one at console.groq.com |
| `ANTHROPIC_API_KEY` | – | Required in live mode. Create one in the Anthropic Console |
| `CLAUDE_MODEL` | – | Required in live mode, a current Claude model id |
| `LIVE_DAILY_CLAUDE_CALLS` | no limit | Claude calls allowed per UTC day in live mode; after that the server answers with mock AI |
| `CLAUDE_INPUT_USD_PER_MTOK`, `CLAUDE_OUTPUT_USD_PER_MTOK` | – | Required in live mode: the price of `CLAUDE_MODEL` in US dollars per million input and output tokens, used to count tutor spending |
| `TUTOR_DAILY_USD` | `1` | What the **Ask AI** tutor may spend per student per UTC day |
| `WHISPER_MODEL` | `whisper-large-v3` | |
| `PORT` | `8080` | |
| `DATA_DIR` | `./data` | SQLite database and recordings |

Keys live only on the server. The apps never see them.

### Deploy your own

The repository has a `Dockerfile` and a Render Blueprint (`render.yaml`). On
[Render](https://render.com), choose **New → Blueprint**, pick this repository, and fill in
`ANTHROPIC_API_KEY`, `GROQ_API_KEY` and `CLAUDE_MODEL` when asked. The server listens on the `PORT`
that Render sets, and `/api/v1/health` is its health check.

## How it works

```
 Android ─┐                         ┌─ Groq Whisper (transcript with timestamps)
 iOS ─────┼── :app:shared ── :core ─┤
 Desktop ─┘   (Compose UI,    │     └─ Claude (verdicts, quotes, follow-up)
              view models)    │
                              └── :server (Ktor, SQLite)
```

| Module | Contents |
|---|---|
| `:core` | Models, scoring, evidence validation, key-point lint, class summary, history, API client, demo repository. Used by the apps and the server |
| `:app:shared` | All screens and view models (Compose Multiplatform), platform audio |
| `:app:androidApp`, `:app:desktopApp`, `app/iosApp` | Thin entry points |
| `:server` | Ktor routes, processing pipeline, Groq and Claude clients, mock mode |

Request and response models are written once in `:core` and used on both sides of the network.

### Platform-specific code

Each platform implements an interface from `commonMain`; `expect fun` is used only for the factories.

| Interface | Android | iOS | Desktop (JVM) |
|---|---|---|---|
| `AudioRecorder` | `AudioRecord`, 16 kHz mono 16-bit PCM written as WAV | `AVAudioRecorder`, Linear PCM 16 kHz mono, WAV | `javax.sound` `TargetDataLine`, WAV |
| `AudioPlayer` | `MediaPlayer` | `AVAudioPlayer` | `javax.sound` `Clip` |
| `MicPermission` | `RECORD_AUDIO` runtime request | `AVAudioSession` record permission | Not needed |
| `AppDirs` | `context.cacheDir` | `NSCachesDirectory` | `java.io.tmpdir/viva` |
| HTTP engine | OkHttp | Darwin | OkHttp |

Audio is WAV, 16 kHz, mono, 16-bit everywhere, so any device can play any recording and the server
never transcodes.

### Code sharing

Generated with `scripts/code-share.sh` (non-blank Kotlin lines, tests excluded):

| Module | Source set | Kotlin lines |
|---|---|---:|
| `core` | androidMain | 4 |
| `core` | commonMain | 1746 |
| `core` | iosMain | 4 |
| `core` | jvmMain | 4 |
| `app/shared` | androidMain | 313 |
| `app/shared` | commonMain | 5135 |
| `app/shared` | iosMain | 210 |
| `app/shared` | jvmMain | 255 |
| `app/androidApp` | main | 29 |
| `app/desktopApp` | main | 11 |
| `server` | main | 1331 |
| **Apps** (`core`, `app`) | **common** | **6881 of 7711 (89%)** |
| **Everything** (with `server`) | **common** | **6881 of 9042 (76%)** |

## How grading stays honest

- **The AI never computes the score.** Claude returns a verdict per key point with quotes. The score
  is computed in shared code: covered 1, partly covered 0.5, missing or incorrect 0; points waiting
  for the teacher are left out until resolved.
- **Every quote is checked against the transcript** in shared code. A quote must appear in the
  segment it cites (exactly, or 80% of its words in order, also across a segment boundary). A verdict
  whose quotes are all invented becomes *missing*. Timestamps come from the transcript, never from
  the model.
- **Unclear audio is not held against the student.** Whisper segments with low confidence are shown
  in grey; an *incorrect* verdict based only on such segments becomes *teacher will check*.
- **Missing points are not revealed.** The student sees feedback, not the statement, so they cannot
  read the answer and repeat it.
- **The teacher has the last word.** Any verdict can be overridden with a note; the score is
  recomputed.
- **The teacher can see how far to trust the AI.** Every point the teacher checks, in agreement or
  not, counts toward the class page's *The AI and you* card: the share of points where the AI and the
  teacher agree, Cohen's kappa, and which verdicts the AI gets wrong most often (for example "the AI
  said partly covered, you said covered"). Computed in shared code from the teacher's own checks.

## Checks

```bash
./gradlew check
```

runs ktlint, detekt, Android lint and all tests (JVM, Android host, iOS simulator, server routes with
`testApplication` in mock mode). CI runs the same on GitHub Actions, plus the Android APK, the desktop
package and the iOS framework.

## Limitations and future work

- No real authentication: a student is identified by the id returned when joining, a teacher by a
  key sent as a header. Fine for a classroom demo, not for production.
- One server, one SQLite file. The hosted demo runs on a free plan without a persistent disk.
- In live mode, recordings and transcripts are sent to Groq and Anthropic, so the demo samples use
  the author's own voice, not real students.
- Future: an IELTS-style speaking practice mode. Misconceptions are grouped by shared words, not by
  meaning, so paraphrases with different words stay apart.

## License

MIT, see [LICENSE](LICENSE).
