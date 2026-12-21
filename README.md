# CareSync

Medication reminders for seniors, with peace of mind for the people who care about them.

**Android app · Kotlin · Jetpack Compose · Firebase**

**[⬇ Download the latest CareSync APK](https://github.com/Neesshh/CareSync/releases/latest/download/CareSync.apk)** · Android 8.0 or newer · [Install steps](#installation)

> **CareSync is a reminder tool, not medical advice.** Always follow your doctor's or pharmacist's instructions. See [Important Limitations](#important-limitations).

## Contents
- [Introduction](#introduction)
- [Features](#features)
- [Important Limitations](#important-limitations)
- [Installation](#installation)
- [Architecture](#architecture)
- [Technologies and APIs](#technologies-and-apis)
- [Development Setup](#development-setup)
- [License](#license)
- [Contributors](#contributors)
- [Project Status](#project-status)
- [Known Issues and Roadmap](#known-issues-and-roadmap)

## Introduction

Independent seniors and patients experiencing cognitive decline struggle to manage complex medication schedules. Their remote adult children or caregivers worry about missed doses and double dosing, but don't have a way to help without constantly nagging.

CareSync is a dual-sided native Android app. The patient gets a simple, high-contrast interface with medication alarms that are hard to miss. A linked caregiver account quietly gets notified only if a dose is missed, creating a safety net that protects the patient without overwhelming them.

## Features

### For patients
- **Never miss a dose.** Medication alarms ring on time, even when the app is closed or the phone is locked
- **Know exactly what to take.** Each reminder shows the medication name and dose, like "Low Dose Aspirin · 81 mg"
- **One tap to log it.** Tapping a reminder opens a large, easy-to-read screen where you mark the dose as **Taken** or **Skipped**, even without internet
- **Need a few more minutes?** Tap **Snooze 15 Min** and the reminder comes back in 15 minutes, still tied to the original dose time
- **Reminders survive a restart.** If your phone turns off or reboots, your alarms come back on their own
- **Works without internet.** Your medication schedule is saved on your phone, so reminders keep working offline and sync when you're back online
- **You decide who helps.** Share a one-time 6-digit code with a family member or caregiver. Nobody can see your information until you approve them, and you can see their name and email before you say yes

### For caregivers
- **Connect with a code.** Enter the 6-digit code from the patient's app to send a link request
- **Respectful by design.** Access only starts after the patient approves, so the patient stays in control
- **Either side can step away.** A link can be ended by the patient or the caregiver, for example if family situations change (security rules ready; in-app button coming next)

### Built for seniors
- Large buttons, big text, and a high-contrast color theme that's easy to read
- Simple, plain-language messages instead of technical errors
- Screens scroll and move above the keyboard, so nothing is hidden on small phones or with large font settings
- A banner on the home screen helps you turn on notifications and alarms if they're switched off

### Private and secure
- Every user only sees their own information, and caregivers only see patients who approved them
- These rules are enforced by the database itself (Firestore Security Rules), not just the app
- Link codes expire after 15 minutes, work only once, and are never stored as plain text
- Signing out removes your medications, schedules, alarms, and reminders from the phone, so the next person can't see them
- If an account's details didn't finish saving during sign-up, CareSync walks the user through finishing setup instead of getting stuck

## Important Limitations

Please read this before relying on CareSync.

- **Not medical advice.** CareSync reminds you to take medications. It does not tell you what, how much, or when to take anything. Always follow your doctor's or pharmacist's instructions, and ask them if you have questions.
- **Not for emergencies.** CareSync does not contact emergency services. If you think someone took too much medication or is having a medical emergency, call 911 or Poison Control (1-800-222-1222 in the U.S.).
- **Your phone has to cooperate.** Reminders can be missed if the phone is off, out of battery, muted, in Do Not Disturb, or if notification or alarm permissions are turned off.
- **Caregiver missed-dose alerts aren't available yet.** Linking works today, but caregivers are not yet notified about missed doses (see [Project Status](#project-status)).
- **Student project in Alpha.** CareSync is a Full Sail University capstone project under active development. It isn't a certified medical device and hasn't been reviewed for healthcare privacy laws such as HIPAA. Please use test information while it's in Alpha.

## Installation

CareSync isn't on the Google Play Store yet, so it's installed from an APK file.

**Requirements:** an Android phone running Android 8.0 or newer.

1. On your phone, download **[CareSync.apk](https://github.com/Neesshh/CareSync/releases/latest/download/CareSync.apk)** (all versions are on the [Releases page](https://github.com/Neesshh/CareSync/releases))
2. Open the file. If Android asks, allow your browser or file app to **install unknown apps**
3. Tap **Install**, then **Open**
4. When CareSync asks, allow **Notifications** so you get medication reminders
5. On Android 14 and newer, turn on **Alarms & reminders** for CareSync when prompted (or in Settings > Apps > CareSync), so alarms ring on time

**Getting started:**
- **Patients:** tap "New here? Create an account", choose **Patient**, and sign in. Tap **Link a Caregiver** to get a code to share with a family member or caregiver. When they send a request, tap **Caregiver Requests** to approve or decline it.
- **Caregivers:** create an account and choose **Caregiver**. Tap **Enter Link Code** and type the patient's 6-digit code. You'll be connected once the patient approves.

## Architecture

CareSync is a native Android app that talks directly to Firebase. There's no separate server: Firestore Security Rules enforce who can read and write each record.

```
┌───────────────────────────────┐
│  Screens (Jetpack Compose)    │  ui/auth, ui/patient, ui/caregiver, ui/home
└──────────────┬────────────────┘
               │ calls
┌──────────────▼────────────────┐
│  Repositories (data/)         │  Auth, users, link codes, care links, sign-out
└───────┬───────────────┬───────┘
        │               │
┌───────▼──────┐ ┌──────▼──────────────────────┐
│  Firebase    │ │  On the phone               │
│  - Auth      │ │  - Room offline cache       │
│  - Firestore │ │  - WorkManager sync         │
│  - Security  │ │  - AlarmManager reminders   │
│    Rules     │ │    (restored after reboot)  │
└──────────────┘ └─────────────────────────────┘
```

### How the main pieces work
- **Accounts:** Firebase Authentication (email and password). Each user has one profile in `users/{uid}` with their role (patient or caregiver).
- **Caregiver linking:** the patient's app creates a one-time code and stores only its SHA-256 hash in `careInvitations`. When a caregiver enters the code, one batch write creates a **pending** link in `careRelationships` and marks the code used. The Security Rules check both halves together. The patient then approves (active) or declines (revoked).
- **Alarms:** medication schedules sync from Firestore into Android's `AlarmManager` (`setAlarmClock`), are saved locally, and are rescheduled after a reboot.
- **Dose logging:** tapping a reminder deep-links into the Reminder Alert screen. Taken or Skipped is saved as a dose log (Room first, then Firestore), with one log ID per scheduled dose so the same dose can't be logged twice. A dose is only saved if the reminder belongs to the signed-in account.
- **Snooze:** Snooze 15 Min schedules a one-time alarm under a separate key, so the recurring schedule isn't affected. When it rings, the reminder keeps the original dose time, so the dose log still matches the real scheduled dose.
- **Offline support:** medications, schedules, and dose logs are cached in Room (SQLite). Changes made offline are uploaded by a WorkManager job once the connection returns.
- **Sign-out cleanup:** one `SignOutManager` stops background sync, cancels alarms, clears leftover notifications, clears the Room cache, and then signs out.

### Data models
- **User profiles:** separate patients from caregivers
- **Medications and schedules:** separate models describe each medication and when its doses are scheduled
- **Dose logs:** every dose is saved as its own record
- **Care relationships and invitations:** links between a patient and a caregiver, and the one-time codes used to create them

### Testing and continuous integration
- **Unit tests** for app logic, run on every pull request
- **UI smoke tests:** Jetpack Compose UI tests check that the main screens load and that buttons take users to the right screen without crashing
- **Firebase Emulator Suite** (Auth, Firestore, Functions) and automatic sample data seeding (`DatabaseSeederTest`) let the team test without touching live data
- **Continuous integration:** GitHub Actions runs the unit tests and builds a debug APK on every pull request, so broken code gets caught before it's merged

## Technologies and APIs

| Area | What we used |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Authentication | Firebase Authentication (email/password) |
| Database | Cloud Firestore |
| Security | Firestore Security Rules |
| Offline cache and sync | Room (SQLite), WorkManager, Kotlin Coroutines |
| Alarms | Android AlarmManager (`setAlarmClock`), BroadcastReceiver (reboot recovery) |
| Notifications | Android NotificationManager / NotificationCompat, notification channels, deep-link PendingIntents |
| Permissions | Android 13+ `POST_NOTIFICATIONS`, Android 14+ exact alarm (Alarms & reminders) |
| Network status | Android ConnectivityManager |
| Splash screen | AndroidX Core SplashScreen |
| Local testing | Firebase Emulator Suite |
| Backend functions | Cloud Functions for Firebase (Node.js), local emulator only for now |
| Testing | JUnit, Compose UI tests |
| CI/CD | GitHub Actions |
| Design | Figma |
| Project management | Jira, GitHub |

## Development Setup

These are the steps to get CareSync building and running on your machine from a fresh clone. If something here doesn't work for you, let the team know so we can fix the README.

### What you need
- Android Studio (latest stable version). It comes with its own JDK, so you don't need to install Java separately.
- Git
- An Android phone on Android 8.0 (API 26) or newer with USB debugging turned on. You can use an emulator too, but check with the instructor before using one for a demo.
- Access to our Firebase project. Ask someone on the team to add you as an Editor.
- Node.js 22 and the Firebase CLI, but only if you want to run the Firebase emulators (optional)

### 1. Clone the repo
```bash
git clone https://github.com/Neesshh/CareSync.git
cd CareSync
git checkout develop
```
We do all our work off `develop`. `main` is protected, so it only gets updated through a reviewed pull request from `develop`.

### 2. Add google-services.json
The app won't build without this file, and it's left out of the repo on purpose.

1. Grab it from the team OneDrive under Documentation > Technical Document.
2. Drop it into the `app/` folder so the path is `CareSync/app/google-services.json`.
3. Don't commit it. It's already in `.gitignore`, so as long as you don't force-add it you're fine.

### 3. Open the project in Android Studio
1. Go to File > Open and pick the `CareSync` folder.
2. Let Gradle sync finish. The first time can take a while (5-10 minutes is normal).
3. If Android Studio pops up asking to upgrade Gradle, the Android Gradle Plugin, or any library, just close it. We change versions as a team so nobody's build breaks.
4. When something shows up red and you hit Alt+Enter, pick **Import**. Don't pick "Add dependency". It adds new library versions that don't work with our setup (we found this out the hard way).

### 4. Run it
1. Plug in your phone (or pair it over Wi-Fi) and accept the USB debugging prompt on the phone.
2. Pick your phone in the device dropdown at the top and hit Run.
3. You should land on the login screen. Tap "New here? Create an account." to make your own test account.

When you first launch the app on Android 13+, allow Notifications when prompted. On Android 14+, tap **Fix in Settings** on the home screen banner to enable Alarms & reminders for CareSync.

### 5. Run the tests
```bash
./gradlew test                  # unit tests, runs on your computer
./gradlew connectedAndroidTest  # UI tests, needs a phone connected
```
You can also just click the green arrow next to a test class in Android Studio.

### 6. Firebase Emulator Suite (optional)
This runs Auth, Firestore, and Functions locally, so you can test without touching the real database.
```bash
npm install -g firebase-tools
firebase login
cd functions && npm install && cd ..
firebase emulators:start
```
The emulator UI is at http://127.0.0.1:4000 (Auth on 9099, Firestore on 8080, Functions on 5001). It uses the `firestore.rules` file from the repo, so you're testing against our actual security rules.

### Security rules
`firestore.rules` in the root of the repo controls who can read and write what in Firestore. If you need to change it:

1. Test the change in the Rules Playground in the Firebase console first.
2. Put it in your PR so someone can review it.
3. Once it's merged, deploy just the rules:
   ```bash
   firebase deploy --only firestore:rules
   ```

Please don't run plain `firebase deploy`. Always add `--only` so you don't accidentally overwrite something else.

### How we use branches
Start from an up-to-date `develop`:
```bash
git checkout develop
git pull
git checkout -b feature/CARE-XX-short-name
```
- Start your commit messages with the ticket number, like `git commit -m "CARE-XX: what you did"`.
- Push your branch and open a PR into `develop`. It needs at least one review.
- Before merge day, pull the latest `develop` into your branch and fix any conflicts on your end:
  ```bash
  git merge origin/develop
  ```

Having `CARE-XX` in the branch name, commits, and PR title links everything to the Jira ticket automatically.

### Where things are
```
app/src/main/java/com/caresync/app/
├── data/          # repositories (Firebase calls), sign-out cleanup
│   ├── local/     # Room offline cache (database, DAOs, entities)
│   └── model/     # User, Medication, Schedule, DoseLog, Name
├── services/      # alarms, notifications, sync worker, reboot recovery
├── ui/
│   ├── auth/      # login, sign up, finish account setup
│   ├── caregiver/ # caregiver-only screens (Enter Link Code, etc.)
│   ├── home/      # home screens
│   ├── patient/   # patient-only screens (Link a Caregiver, Caregiver Requests, Reminder Alert, etc.)
│   └── theme/     # colors, Inter font, CareSync theme
└── MainActivity.kt  # app entry point and screen navigation
```
To add a new screen, check the comment at the top of `CareSyncApp()` in `MainActivity.kt`.

### Common problems
| Problem | What to do |
|---|---|
| `File google-services.json is missing` | You skipped step 2. Put the file in `app/`. |
| Kotlin version mismatch error | Pull the latest `develop`. Don't change the Kotlin version yourself. |
| Errors about `compileSdk` or the Gradle plugin version | Usually from clicking "Add dependency". Run `git diff gradle/libs.versions.toml app/build.gradle.kts` and undo whatever got added. |
| `PERMISSION_DENIED` from Firestore | The security rules blocked it. Make sure you're signed in and only reading your own data. If it still fails, ask in Discord. |
| Test alarm or notifications don't show up | Turn on Notifications and Alarms & reminders for CareSync in your phone's settings. |

## License

CareSync is licensed under the [MIT License](LICENSE).

## Contributors

CareSync is built by Team 01 for Full Sail University's Software Development capstone.

| Name | GitHub | Role |
|---|---|---|
| Albert Tagoe | [@tagoedev](https://github.com/tagoedev) | Offline-first local persistence and background sync layer (Room SQLite), and CI/CD DevOps |
| Blake Hellenbrand | [@Spageetus](https://github.com/Spageetus) | Theme and branding, and the caregiver's Patient Select screen |
| Jamel Mott Jr. | [@Neesshh](https://github.com/Neesshh) | Authentication, caregiver linking, Firestore Security Rules |
| Miguel A. Cordova III | [@macordova3](https://github.com/macordova3) | Offline-first medication alarms and notifications (Android 13/14+ permissions, reboot recovery, Firestore sync, recurring rescheduling), the Reminder Alert screen for logging doses, and 15-minute snooze |
| Nelson Sung | [@swolbroham](https://github.com/swolbroham) | Firestore data models (User, Medication, Schedule, DoseLog, Name) that the whole app is built on, user profile getters, and data model testing |

CareSync is maintained by Team CareSync.

## Project Status

CareSync is in **Alpha** and under active development as a Full Sail University capstone project.

**Working now:**
- Sign up and log in as a patient or caregiver, with a guided "finish setting up" screen if an account's details didn't save
- Caregiver linking: patient shares a one-time code, caregiver enters it, patient approves or declines
- Medication alarms synced from the patient's schedule, firing even when the app is closed or the phone is locked, and restored after a reboot
- Tapping a reminder opens a full-screen Reminder Alert to mark a dose as Taken or Skipped, which is saved as a dose log (works offline)
- Snooze 15 Min on the Reminder Alert, keeping the original dose time
- Offline cache with automatic sync when the connection returns
- Signing out clears the patient's data, alarms, and notifications from the phone
- Notification and alarm permission handling for Android 13+ and 14+
- CareSync splash screen, app icon, and theme
- Automatic tests and APK builds on every pull request (GitHub Actions)

**Coming next:**
- Caregiver dashboard and patient selection screen
- Ending a care link from either side in the app
- Adding medications and schedules in the app
- Caregiver missed-dose alerts

## Known Issues and Roadmap

### Known issues
- Seeding sample data requires signing in to a test account first (or using admin credentials), because the security rules block writes from users who aren't signed in
- Changes made offline that haven't uploaded yet are lost if the user signs out before reconnecting
- Firebase's own offline copy of Firestore data isn't cleared on sign-out yet (the app's Room cache and alarms are)

### Roadmap
- **Stronger link-code protection:** longer codes and Firebase App Check, so only the real CareSync app can try codes. If the team moves to a server option (Firebase's Blaze plan or Azure), code checks and failed-attempt limits will move to server-side functions.
- **Unsynced changes warning:** warn before signing out if some changes haven't uploaded yet
- **Clear Firebase's offline cache on sign-out**
