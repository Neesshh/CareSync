# CareSync

Medication reminders for seniors, with peace of mind for the people who care about them.

**Android app · Kotlin · Jetpack Compose · Firebase**

## Contents
- [Introduction](#introduction)
- [Features](#features)
- [Technologies](#technologies)
- [Installation](#installation)
- [Development Setup](#development-setup)
- [License](#license)
- [Contributors](#contributors)
- [Project Status](#project-status)
- [Known Issues and Roadmap](#known-issues-and-roadmap)

## Introduction

Independent seniors and patients experiencing cognitive decline struggle to manage complex medication schedules. Their remote adult children or caregivers worry about missed doses and double dosing, but don't have a way to help without constantly nagging.

CareSync is a dual-sided native Android app. The patient gets a simple, high-contrast interface with medication alarms that are hard to miss. A linked caregiver account quietly gets notified only if a dose is missed, creating a safety net that protects the patient without overwhelming them.

## Features

### Accounts and caregiver linking
- Patients and caregivers can create an account and sign in with email and password
- Users pick their role (patient or caregiver) when they sign up
- Patients can generate a 6-digit link code (expires in 15 minutes) to connect with a caregiver
- Security rules make sure users only see their own data, and caregivers can only read data from patients they're linked to

### Alarms and notifications
- Medication alarms ring on time using Android's alarm clock system, even when the app is closed or the phone is locked
- Each alarm notification shows the medication name and dose (like "Low Dose Aspirin · 81 mg")
- Tapping the notification opens CareSync right to the home screen
- On Android 13 and newer, the app asks for notification permission, and a banner on the home screen takes users straight to the settings if alarms or notifications are turned off
- Scheduled alarms are saved locally and automatically restored after a phone restart, so patients don't miss reminders after rebooting

### Theme and branding
- Custom CareSync logo and app icon
- High-contrast color theme and Inter typography designed for easy reading
- Splash screen with the CareSync logo when the app opens

### Data models
- **User profiles:** CareSync's data model separates patients from caregivers
- **Medications and schedules:** separate models describe each medication and when its doses are scheduled
- **Dose logs:** every dose is saved as its own record

### Testing and continuous integration
- **Offline testing and sample data:** the Firebase Emulator Suite (Auth, Firestore, Functions) and automatic sample data seeding (`DatabaseSeederTest`) let the team test patient and caregiver accounts without touching live data or hitting usage limits
- **UI smoke tests:** Jetpack Compose UI tests check that the main screens load and that buttons take users to the right screen without crashing
- **Continuous integration:** GitHub Actions runs the unit tests and builds a downloadable debug APK on every pull request, so broken code gets caught before it's merged

## Technologies

| Area | What we used |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Authentication | Firebase Authentication (email/password) |
| Database | Cloud Firestore |
| Security | Firestore Security Rules |
| Alarms | Android AlarmManager (`setAlarmClock`), notifications |
| Splash screen | AndroidX Core SplashScreen |
| Local testing | Firebase Emulator Suite |
| Backend functions | Cloud Functions for Firebase (Node.js) |
| Testing | JUnit, Compose UI tests |
| CI/CD | GitHub Actions |
| Design | Figma |
| Project management | Jira, GitHub |

## Installation

CareSync isn't on the Google Play Store yet, so it's installed from an APK file.

**Requirements:** an Android phone running Android 8.0 or newer.

1. Download the latest `CareSync.apk` from the team's release link
2. Open the file on your phone. If Android asks, allow your browser or file app to **install unknown apps**
3. Tap **Install**, then **Open**
4. When CareSync asks, allow **Notifications** so you get medication reminders
5. On Android 14 and newer, turn on **Alarms & reminders** for CareSync when prompted (or in Settings > Apps > CareSync), so alarms ring on time

**Getting started:**
- **Patients:** tap "New here? Create an account", choose **Patient**, and sign in. Tap **Link a Caregiver** to get a code to share with a family member or caregiver.
- **Caregivers:** create an account and choose **Caregiver**. Linking with a patient's code is coming soon.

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
├── data/          # repositories (Firebase calls) and data models
│   └── model/     # User, Medication, Schedule, DoseLog, Name
├── services/      # alarms, notifications, and reboot recovery
├── ui/
│   ├── auth/      # login and sign up
│   ├── home/      # home screens
│   ├── patient/   # patient-only screens (Link a Caregiver, etc.)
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

CareSync was built by Albert, Blake, Jamel, Miguel, and Nelson (Team 01) for Full Sail University's Software Development capstone. The project is maintained by the team.

## Project Status

CareSync is in **Alpha** and under active development as a Full Sail University capstone project.

**Working now:**
- Sign up and log in as a patient or caregiver
- Patients can generate a link code for a caregiver
- Test medication alarms that fire even when the app is closed or the phone is locked, and automatically restore after a device reboot
- Notification and alarm permission handling for Android 13+ and 14+
- CareSync splash screen, app icon, and theme typography on the login and sign-up screens
- Automatic tests and APK builds on every pull request (GitHub Actions)

**Coming next:**
- Caregivers entering a link code to connect with a patient
- Adding medications and schedules
- Logging doses (taken or skipped)
- Caregiver dashboard and missed-dose alerts

## Known Issues and Roadmap

### Known issues
- No critical bugs in the current build
- Seeding sample data now requires signing in to a test account first (or using admin credentials), because the security rules block writes from users who aren't signed in

### Roadmap
- **Caregiver code entry:** caregivers enter the patient's link code to connect. For now the code is checked in the app and protected by security rules. If we move to Firebase's paid Blaze plan, code checks and failed-attempt lockouts will move to Cloud Functions.
- **Offline support:** save schedules and dose logs on the phone with Room (SQLite) so alarms and check-ins keep working offline, then sync to Firestore with WorkManager when the connection comes back