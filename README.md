# CareSync
Android medication reminder app for seniors with a caregiver portal (Kotlin, Jetpack Compose, Firebase)








## Contributors
- CareSync was built by Albert, Blake, Jamal, Miguel, and Nelson for Full Sail University’s Software Development capstone.
  
## Features
- **User profiles** — CareSync’s data model distinguishes patients from caregivers.
- **Medications and schedules** — Separate models describe a medication and when its doses are scheduled.
- **Dose logs** — CareSync’s data model represents individual dose records.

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

If you're testing alarms or notifications, go into your phone's Settings > Apps > CareSync and turn on Notifications and Alarms & reminders.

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
├── services/      # alarms and notifications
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

## Licensing
- CareSync is licensed under the [MIT License](LICENSE).
