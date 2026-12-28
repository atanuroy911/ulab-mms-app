# ULAB MMS for Android

One native app (Kotlin, Jetpack Compose) for students and teachers. It talks to the website's GraphQL API
(`/api/graphql` in the `ulab-mms` project next to this one); there is no other server and nothing to set up in Google Cloud.

**[Download the app](https://github.com/atanuroy911/ulab-mms-app/releases/latest/download/ulab-mms.apk)** (Android 8 or newer)

![Student](docs/student.png)
![Teacher](docs/teacher.png)

| Students | Teachers |
| --- | --- |
| Home: today's classes with a check-in button once one is open, attendance, open exams | Home: today's classes with one button to start each, who came, and what is waiting (on the phone too, looked for every two hours by day) |
| Courses, marks, class figures, grade as far as the teacher shows it, how many classes bring attendance back | Courses: add, change, finish, archive; exams and weights with a check that they make 100 |
| Check in by scanning the code, also the live one and with the location check | Attendance: the code full screen with a live count, or by hand; for an earlier day too; delete a class; check-in settings (live code, place, coming late) |
| Updates, on the phone too (looked for about every 30 minutes) | Students: paste a class list, status, probation, each student's marks; sorted by marks or attendance |
| Project group: make, join, name, leave | Marks with COs, find a student, only those not marked, take a mark away; mark tools (attendance marks, missed quizzes, grace, another scale), each shown before it is done; one table of all marks, CO-PO attainment |
| Capstone group, title, grade, weekly journal | Project groups and rubric scores; quick exam results, marking written answers, taking it again, cancelling a paper, a question that was wrong |
| Quick exams: take them here, with every kind of question, photos of work, a calculator and a code runner; the result afterwards | Quick exams: write them card by card or paste many at once, settings, publish, results, mark written answers |
| Capstone peer review | Marks by CO or question by question; CO-PO mapping and CO marks |
| | Capstone: marks by rubric, quick grade for any group, overview, read and review journals, reminders |
| | Course file and marks to open or share, reports to print, grade changes after finishing with their forms, import a course, signature, resources, sent mail |
| Report a problem | Search; report a problem |

Links in the website's emails open in the app: its pages for courses, quick exams and the capstone. Anything the app has no page
for opens in the browser.

Still on the website, one tap away and signed in: running the checks on practical answers, passkeys, security and AI assistant
settings, and everything for admins and coordinators.

Marks and attendance can be taken without a connection: they wait on the phone and go out by themselves. Nothing somebody else entered
meanwhile is overwritten; the teacher is asked. A reminder comes 10 to 20 minutes before a class (*Account*, Class reminders).

Without a connection the main pages show what they had last, and from when. A long press on the app's icon goes straight to checking in,
the courses or the search.

Today's classes can also be on the phone's home screen, as a widget (*Account*, Today's classes on your home screen): a tap opens the
class, or straight away its code for a teacher and checking in for a student.

A letter grade shows only once every part of the grade has marks.

It looks like the website: its logo, which the app loads from the site, and the person's own colours, design, background and icon style
(*Account*, Colours and design). That choice is kept with the account, so it is the same in the app and on the website; dark or light is
the phone's own. Every page under the main ones says where it is, like *Courses › CSE 2101 · Section 1 › Students*, and each step can be tapped.

The app is only a client: every rule and every figure comes from the server. What it doesn't do itself opens on the website in a
browser tab over the app, signed in already.

## Build

Android Studio opens this folder as it is. On the command line, with JDK 21 and `sdk.dir` in `local.properties`:

    ./gradlew :app:assembleDebug                      app/build/outputs/apk/debug/app-debug.apk
    ./gradlew :app:testDebugUnitTest :app:lintDebug

The debug app installs beside the real one. Its sign-in page has a **Server** button to point it at a test server.

### Against sample data

In `ulab-mms`: `npm run demo` (it prints its port). Then `adb reverse tcp:PORT tcp:PORT` and set the server to
`http://localhost:PORT`. `./gradlew :app:assembleRehearsal` is the release exactly as shrunk, for `http://localhost:3002`.

### Release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` and push to `main`.
2. That's all: `.github/workflows/release.yml` tests, builds and signs it and publishes the release `v<versionName>` with
   `ulab-mms.apk`. The website's page `/app` always offers the newest one, and the app offers it by itself. After the update
   everyone signs in once more.

A push that leaves `versionName` alone is only tested. Releases are signed with one key, kept outside this repository and in its
Actions secrets (`SIGNING_KEY` in base64, `SIGNING_PASSWORD`). **It can't be replaced**: phones only accept an update signed with
the same key. To sign on your own computer, put `keystore.properties` here (not in git): `storeFile=`, `storePassword=`,
`keyAlias=ulab-mms`, `keyPassword=`; then `./gradlew :app:assembleRelease`.

Publish the website first when its API changed: until it runs that version, new pages in the app say the website doesn't have it yet.

## How it works

- **Signing in** (`data/SignIn.kt`): the phone's browser opens `/app-signin`; the person signs in as on the website and is sent
  back with a one-use code, which only this app can swap for tokens (PKCE). The app never sees a password.
- **Tokens** (`data/SessionStore.kt`): encrypted with a key in the Android Keystore, left out of backups. An hour each, renewed by
  `data/Api.kt`; 60 days without use signs the phone out. *Account* lists a person's phones and can sign one out.
- **API**: queries are in `app/src/main/graphql`, checked against `schema.graphqls` when building. After changing the server's schema:
  `npx tsx scripts/export-graphql-schema.ts ../ulab-mms-app/app/src/main/graphql/schema.graphqls` in `ulab-mms`.
- **Updates** (`data/Updater.kt`): looked for when the app opens and once a day; downloads the release, checks that it is this app and
  newer, and hands it to the phone's installer (Android asks people once to allow that). The first start of a new version signs out.
- **Waiting work** (`data/Unsent.kt`): each mark is kept with the value that was there when it was typed. Before sending, the exam is
  asked for again and `judge()` decides: send, already there, or changed meanwhile. A day's attendance goes out once the teacher is
  finished with the sheet, to a class of its own. It is encrypted, survives an update's sign-out, and goes when the person signs out or
  somebody else signs in.
- **Class reminders** (`data/Reminders.kt`): one alarm for the next class, from the classes the phone has. Set again at every start and
  whenever the app looks for news, so a restarted phone gets it back.
- **English and Bangla**: people choose on the sign-in page or under Account; it stays on the phone. The code is written in
  English, and `app/src/main/res/raw/bn.txt` has the Bangla of each text (its first lines say how to write one). A new text needs
  a line there, otherwise it shows in English; debug builds log those (`adb logcat -s Bangla`). `ui/Words.kt` has the `Text` and
  `Icon` that translate, `Raw` is for what people wrote themselves (questions, answers, journals, comments), and `tr()` for the rest.
- **Old versions**: raise `minimumBuild` in the server's `lib/graphql/resolvers.ts` and older builds ask to be updated.
- **Links** (`AndroidManifest.xml`, `data/Routes.kt`): Android opens them here because the website vouches for the app in
  `public/.well-known/assetlinks.json` (in `ulab-mms`), which names the release key. Checked by the phone when it installs the app.
- **Quick exams** (`ui/student/ExamModel.kt`): the server deals the paper, keeps the clock and refuses what is late. The app saves every
  answer as it is given, keeps what isn't confirmed yet on the phone (`data/ExamAnswers.kt`, gone once saved), and records leaving the
  exam like the website does. No screenshots and no overlays while a guarded paper is open. Maths is shown with KaTeX's fonts
  (`licenses/KaTeX-MIT.txt`) in views without scripts; practical answers run in the website's own workers (`assets/exam/runner.html`).
- Emails, phone numbers and photos are not in the API. What is stored on the phone: the person's name and ID, the logo
  (`data/Brand.kt`), unsent exam answers and peer review drafts, files people download (`data/Files.kt`, in the app's cache), and the last
  answers of the pages that only show something (`data/Kept.kt`): encrypted with the same key as the tokens, left out of backups, not
  shown after 14 days, deleted when signing out. Pages with a form are never among them, so old settings can't be saved over new ones.
- **Where you are** (`ui/Crumbs.kt`): the line under the title. Tapping a step leaves through the page's own way out, so one with unsaved
  work asks first (`careful` in `ui/Parts.kt`).
- **Look**: `ui/Skins.kt` has the website's designs, accents and backgrounds (`lib/appearance.ts` and the stylesheets in `ulab-mms`),
  `data/Appearance.kt` keeps the choice in step with the account, `ui/Theme.kt` makes colours and type of it. `ui/Look.kt` has the tiles and
  lists, `ui/Tabs.kt` the floating tabs, `ui/Forms.kt` the fields and sheets. A new design on the website shows here as Classic until it is
  added to `Skins.kt`. Fonts: Geist, Geist Mono, Space Grotesk, Orbitron and Oswald, all under the OFL (`licenses/`).
- **Widget** (`TodayWidget.kt`, `data/Today.kt`): the same classes as on Home, looked for about every 30 minutes by day and whenever the app
  is left. Anybody holding the phone can read it, so it has courses, times and rooms only. Signing out empties it.
- **Name and icon**: "MMS App", with the pen and the sun of the university's crest on its blue (`ic_app_*.xml`). The website saved to the
  home screen is "ULAB MMS" with the whole crest on white, so the two can be told apart. Android can't change them from the server, so
  another icon needs a release.
