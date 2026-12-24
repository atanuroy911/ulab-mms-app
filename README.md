# ULAB MMS for Android

One native app (Kotlin, Jetpack Compose) for students and teachers. It talks to the website's GraphQL API
(`/api/graphql` in the `ulab-mms` project next to this one); there is no other server and nothing to set up in Google Cloud.

**[Download the app](https://github.com/atanuroy911/ulab-mms-app/releases/latest/download/ulab-mms.apk)** (Android 8 or newer)

![Student](docs/student.png)
![Teacher](docs/teacher.png)

| Students | Teachers |
| --- | --- |
| Home: attendance, open exams, what needs attention | Courses with their figures, and what still needs doing |
| Courses, marks, class figures, grade as far as the teacher shows it | Every page of a course on the website one tap away: exams, CO-PO, project, quick exams, exports |
| Check in by scanning the code, also the live one and with the location check | Start and close a class, show the code full screen with a live count |
| Updates, on the phone too (looked for about every 30 minutes) | Attendance by hand, for one or for everyone |
| Capstone group, grade, weekly journal | Enter marks, with COs; class totals and grades |
| Quick exams: what is open; the exam itself runs in the browser | Capstone groups: members, what waits for you; marking is on the website |

A letter grade shows only once every part of the grade has marks.

It looks like the website: its colours (dark, light or as the phone), its font and its logo, which the app loads from the site.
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
   `ulab-mms.apk`. The website's page `/app` always offers the newest one, and the app tells people that it is out.

A push that leaves `versionName` alone is only tested. Releases are signed with one key, kept outside this repository and in its
Actions secrets (`SIGNING_KEY` in base64, `SIGNING_PASSWORD`). **It can't be replaced**: phones only accept an update signed with
the same key. To sign on your own computer, put `keystore.properties` here (not in git): `storeFile=`, `storePassword=`,
`keyAlias=ulab-mms`, `keyPassword=`; then `./gradlew :app:assembleRelease`.

The website must be running a version that has `/app-signin` first.

## How it works

- **Signing in** (`data/SignIn.kt`): the phone's browser opens `/app-signin`; the person signs in as on the website and is sent
  back with a one-use code, which only this app can swap for tokens (PKCE). The app never sees a password.
- **Tokens** (`data/SessionStore.kt`): encrypted with a key in the Android Keystore, left out of backups. An hour each, renewed by
  `data/Api.kt`; 60 days without use signs the phone out. *Account* lists a person's phones and can sign one out.
- **API**: queries are in `app/src/main/graphql`, checked against `schema.graphqls` when building. After changing the server's schema:
  `npx tsx scripts/export-graphql-schema.ts ../ulab-mms-app/app/src/main/graphql/schema.graphqls` in `ulab-mms`.
- **Old versions**: raise `minimumBuild` in the server's `lib/graphql/resolvers.ts` and older builds ask to be updated.
- Emails, phone numbers and photos are not in the API. Nothing from the server is stored on the phone except the person's name and ID
  and the logo (`data/Brand.kt`).
- **Look**: `ui/Theme.kt` has the colours, `ui/Look.kt` the tiles and lists, `ui/Tabs.kt` the floating tabs. The font is Geist
  (`licenses/Geist-OFL.txt`).
