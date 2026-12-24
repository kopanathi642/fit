# Put FitX on Google Play

Do these steps once, in this order. Steps 1 to 5 take about an hour. Google's own checks and the test period take longer.

## 0. Check the name first

Other companies already use the name FitX for fitness. A German gym chain with more than 100 gyms has a [FitX app](https://apps.apple.com/app/id6444621085), and Google Play has another app called [FitX-Your AI Health Companion](https://play.google.com/store/apps/developer?id=Fit+X). Google Play can remove an app whose name or logo is too close to someone else's brand, and the owner of a brand can take legal steps.

Before you publish, pick a name that nobody uses for a fitness app, and search for it on Google Play and in the trademark register of your country (for India: <https://ipindia.gov.in>). Do this before step 2, because the app ID contains the name and can never be changed. If you are unsure, ask a lawyer.

## 1. Turn on accounts and backup

FitX works without an account. To let people save their progress, your Firebase project needs three switches.

1. Open <https://console.firebase.google.com> and choose your project `fit-x-9ffdb`.
2. Go to Authentication, Sign-in method, and enable **Email/Password**.
3. Go to Firestore Database and create a database in **production mode**. For users in India, choose the location `asia-south1`. The location cannot be changed later.
4. In Firestore, open **Rules**. Delete what is there, paste everything from [`firestore.rules`](../firestore.rules) and press **Publish**. These rules make sure that each person can only reach their own data.

**Google sign-in (if you want it).** Enable Google in the same Sign-in method list. Open it again, copy the *Web client ID* and paste it after `fitx.googleWebClientId=` in `gradle.properties`. In Project settings, under your Android app, add the SHA-1 of each key you use:

- the test key in this project: `43:29:45:93:43:51:4D:FA:E5:2C:88:0B:9C:6E:4D:29:B9:AC:41:39`
- your upload key from step 4
- Google Play's own key, which you find in Play Console under App integrity after your first upload

Then download `google-services.json` again and replace `app/google-services.json`. Until the Web client ID is filled in, the Google button stays hidden.

## 2. Choose the final app ID

The app ID is now `com.example.fitx`. Google Play does not accept names that start with `com.example`, and an ID can never be changed after publishing.

1. In Firebase, open Project settings, press **Add app**, choose Android and enter `com.kopanathi.fitx` (or another name you own).
2. Download the new `google-services.json` and replace `app/google-services.json`.
3. In `gradle.properties`, set `fitx.applicationId=com.kopanathi.fitx`.

## 3. Add your name and email

1. In `gradle.properties`, fill in `fitx.contactName` and `fitx.contactEmail`. Use an address that you read. People will write to it.
2. Run `python3 tools/site.py` (on Windows `python tools\site.py`). It makes the privacy policy and the account deletion page in `docs/site`. Read both. The privacy policy is a draft that describes what this app does today. I am not a lawyer, so have it checked if you can.
3. Put the pages and the database rules online:

   ```
   npx firebase-tools login
   npx firebase-tools deploy --only hosting,firestore:rules --project fit-x-9ffdb
   ```

   Your links are then `https://fit-x-9ffdb.web.app/privacy.html` and `https://fit-x-9ffdb.web.app/delete-account.html`.

## 4. Make your upload key

Run this once and choose a strong password. Keep the file and the password in two safe places. **Never put them on GitHub or in a chat.**

```
keytool -genkeypair -keystore upload.jks -alias fitx -keyalg RSA -keysize 2048 -validity 10000
```

Put `upload.jks` in the main project folder and create a file `keystore.properties` next to it:

```
storeFile=upload.jks
storePassword=your password
keyAlias=fitx
keyPassword=your password
```

Both files are ignored by git.

## 5. Build the file for Google Play

On Windows, use `gradlew.bat` instead of `./gradlew`.

```
./gradlew bundleRelease
```

The result is `app/build/outputs/bundle/release/app-release.aab`. For every later update, raise `versionCode` by 1 in `app/build.gradle.kts` first.

If you like, GitHub can build it for you. Save two repository secrets, `FITX_KEYSTORE_BASE64` (the output of `base64 -w0 upload.jks`) and `FITX_KEYSTORE_PASSWORD`. The build then offers a signed `FitX-play-bundle`.

## 6. Fill in Play Console

Create the app in <https://play.google.com/console>. The texts are in [`PLAY_LISTING.md`](PLAY_LISTING.md) and the pictures in [`store`](store). Take at least four screenshots on your own phone.

Answers for the forms under **App content**:

| Form | Answer |
| --- | --- |
| Privacy policy | your `privacy.html` link |
| App access | Everything can be used without an account |
| Ads | No |
| Target audience | 18 and over |
| Health apps | Health and fitness: activity and fitness |
| Data safety: collects data | Yes |
| Data safety: encrypted on the way | Yes |
| Data safety: people can ask for deletion | Yes, with your `delete-account.html` link |

Answers for the data types in **Data safety**. Nothing is shared or sold. Everything except diagnostics is optional, because it only leaves the phone when someone makes an account.

| Data | Collected | Why |
| --- | --- | --- |
| Name, email address, user ID | Yes | Account and app functions |
| Health info (height, weight, limits, pain) | Yes | App functions, personalisation |
| Fitness info (workouts, reps, streak) | Yes | App functions, personalisation |
| Diagnostics (Google's MediaPipe body tracker) | Yes | Analytics by Google, see <https://developers.google.com/edge/mediapipe/legal/tos> |
| Photos and videos | No | Camera pictures never leave the phone |

## 7. Test, then publish

1. Upload the `.aab` to **Internal testing** first and install it on your own phone from the Play link.
2. If your developer account is a personal one made after 13 November 2023, Google wants a **closed test with at least 12 people for 14 days in a row** before you can publish. Ask more than 12, so nobody leaving stops the clock. See <https://support.google.com/googleplay/android-developer/answer/14151465>.
3. Then press **Apply for production** and answer the questions about your test.

## Before you press publish

- [ ] Finish one full workout with the camera on your own phone, in the room where you train
- [ ] Create an account, sign out, sign in on a second phone and see your streak
- [ ] Delete that account in the app
- [ ] Ask someone who speaks Hindi and someone who speaks Telugu to check the coach's sentences
- [ ] Try an older, cheaper phone
- [ ] Open both web links on a phone
