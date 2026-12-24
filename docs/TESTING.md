# What was tested

Everything below runs again on GitHub with each push. The pictures and logs of a run are under **Actions**.

## The rep counter

The counter was tested with what Google's body-tracking model really sees, not with made-up numbers.

| Test | Result |
| --- | --- |
| 24 exercises with full reps, filmed with the 3D person, from the front or the side | every rep counted |
| Dark gyms, a heavy and a small body, the phone on the floor or on a table (9 films) | 8 counted right; in 1 the tracker did not find the lying person, so nothing was counted |
| Half reps (8 films of 7 exercises) | none counted; in 6 of the 8 films the coach also says what to change |
| Plank and wall sit | held time is right |
| A video of a real person doing squats | 2 of 2 counted |
| A photo of a squat, a person dancing, someone marching or talking | no squats counted |
| An empty room in front of the camera for 20 seconds | nothing counted |

These tests use the "full" version of Google's model. The app ships the faster "lite" version, so that one was run inside the app on Android 14 with six of the films. It counted all of them right.

## The app on an Android phone

A test uses the app on an Android 14 emulator the way a person would. It taps, types and reads the screen.

| Test | Result |
| --- | --- |
| New person: all 8 questions, plan, 3D body | passed |
| Whole workout without the camera, from warm-up to streak 1 | passed |
| Whole workout counted by the body tracker, up to the streak | passed |
| A set without reps, or saved impossibly fast, is refused | passed |
| Library, search, muscle map, progress, studio, voice, coach | passed |
| Camera question, live camera, empty room | passed |
| Everything is still there after a restart | passed |
| Create an account, back up, sign out, wrong password, restore as on a new phone, delete the account (with a test copy of Firebase) | passed |
| The reminder comes only while the workout is open | passed |
| The shrunk release app: plan, workout, camera with body tracker, five fresh starts | passed |

## Rules and movements

- 46 logic tests: plans, limits, streaks, rest days, ranks, workout flow, languages, rep counter.
- 15 database rule checks: people reach their own data and nobody else's.
- 9,240 poses of the 3D trainer on 8 bodies: no feet through the floor, no sliding feet, no impossible joints.
- All native libraries load on phones with 16 KB memory pages, which Google Play asks for.

# What was not tested yet

These need a person, a real phone or your own accounts.

- **A real person in front of a real phone.** The real-person video covers squats only. Try each exercise at home and tell the counter's mistakes. The limits are in `core/Pose.kt`.
- **Real phones.** Speed, heat and battery were not measured. If a phone is slow, the 3D picture gets simpler by itself.
- **Hindi and Telugu sentences** were not checked by a native speaker.
- **Your own Firebase project.** Sign-in, backup and Google sign-in work only after the steps in [RELEASE.md](RELEASE.md).
- **The Google Play review.**

# What is not in this version

- Community, friends, chat and leaderboards. They need a server, moderation and reporting before Google Play accepts them, so there is no empty tab for them.
- Videos of real people. The demos are 3D.
- Screens in Hindi or Telugu. The coach speaks and writes them, but buttons and texts are in English.
- A character face made from a photo.
- A chatbot. The coach answers fixed questions from the person's own plan and history.
- Offline speech for a language that the phone has no voice for. The text still shows on the screen.
