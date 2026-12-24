# FitX

FitX is an Android fitness trainer. It takes a person's details and goal, builds a new workout for every training day, checks through the camera that the work is really done, and rewards it with a streak. A 3D character with the person's own body shape trains with them.

![Six screens of the app](docs/pictures/screens.jpg)

Home, a workout, the joints that the camera finds (on a test film), now and goal, the muscle map and progress.

## What it does

- **Personal plan.** Onboarding asks for body, goal, level, time, place, equipment, limits and free days. Each day gets its own workout, with the reasons behind it. The plan gets harder or easier with the results.
- **Live AI trainer.** The camera counts reps, times holds and corrects form. Half reps don't count. Everything is worked out on the phone.
- **Video training.** The same workout with 3D demos and no camera. People enter their own reps. Moving between the two keeps every finished set.
- **3D twin.** The character's height, weight and muscle follow the person's real numbers. My Studio changes the face, clothes, gym and light. *Now and goal* shows both bodies side by side.
- **Streaks and ranks.** Only finished planned workouts count. Rest days are safe, and streak savers cover a missed day.
- **Coach voice** in English, Hindi and Telugu, with the phone's own speech engine.
- **Accounts are optional.** They back everything up to Firebase and can be deleted in the app.

"AI" here means a body-tracking model and training rules that run on the phone. There is no chatbot behind it, so it costs nothing to run and works offline.

## Open it

1. Open this folder in a current version of Android Studio and wait for the first sync.
2. Press Run.

From a terminal: `./gradlew assembleDebug`. The first build downloads Google's body-tracking model (5.5 MB) once.

Every push is also built and tested on GitHub. Open **Actions**, choose the newest run and download **FitX-test-apk** at the bottom of the page.

## Publish it

Follow [docs/RELEASE.md](docs/RELEASE.md) step by step. What was tested, and what was not, is in [docs/TESTING.md](docs/TESTING.md).

## Where things are

| Folder | What is in it |
| --- | --- |
| `app/src/main/java/com/kopanathi/fitx/core` | The brain, in plain Kotlin: exercises, planner, streaks, rep counter, workout flow, coach sentences |
| `.../live` and `.../camera` | The running workout, the voice, the camera and the body tracker |
| `.../data` | Storage on the phone and backup to Firebase |
| `.../ui` | The screens |
| `.../trainer` and `app/src/main/assets/trainer` | The 3D trainer: body, clothes, movements and gyms (Three.js) |
| `app/src/test` and `app/src/androidTest` | Tests of the logic, and tests that use the app on an Android phone |
| `tools` | Scripts that made the 3D body, check the movements and run the phone tests |
| `firestore.rules` | Who may read what in the database |

Licences of everything that was not written for FitX are in [CREDITS.md](CREDITS.md).
