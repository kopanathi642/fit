package com.kopanathi.fitx

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.kopanathi.fitx.core.Phase
import com.kopanathi.fitx.core.Proof
import com.kopanathi.fitx.core.Source
import com.kopanathi.fitx.data.Db
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** One whole workout on a phone, from the first screen to the streak. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class WorkoutTest {
    private val phone = Phone()
    private val state get() = phone.app.store.state.value

    @Test fun a_new_person_gets_a_plan(): Unit = with(phone) {
        runBlocking {
            app.loaded()
            app.store.wipe(app.store.state.value.owner)
        }
        open()
        find(tag("start"), 40_000)
        rest(9000)
        shot("welcome")
        tap(tag("start"))
        type(tag("name"), "Kumar")
        shot("about_you")
        tap(tag("next"))
        find(text("Your height and weight"))
        rest(3500)
        shot("height_weight")
        tap(tag("next"))
        find(text("Which is closest to you now?"))
        rest(1200)
        shot("body_now")
        tap(tag("next"))
        find(text("What are you working towards?"))
        rest(3500)
        shot("body_goal")
        tap(tag("next"))
        find(text("Pick your goals"))
        shot("goals")
        tap(tag("next"))
        find(text("How do you train?"))
        tap(By.text("10 min").also { reach(it) })
        rest(600)
        shot("how")
        tap(tag("next"))
        find(text("Which days suit you?"))
        val today = LocalDate.now().dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        if (!find(text(today)).isSelected && find(text(today)).parent?.isSelected != true) tap(text(today))
        rest(500)
        shot("days")
        tap(tag("next"))
        find(By.textStartsWith("Your plan is ready"))
        rest(700)
        shot("plan_ready")
        tap(tag("next"))
        find(tag("startWorkout"), 20_000)
        rest(4500)
        shot("home")
        assertEquals("Kumar", state.profile?.name)
        assertEquals(10, state.profile?.minutes)
        assertTrue(LocalDate.now().dayOfWeek in state.profile!!.days)
        assertEquals("0", words().first { it == "0" })
    }

    @Test fun b_the_workout_must_really_be_done(): Unit = with(phone) {
        open()
        tap(tag("startWorkout"), 30_000)
        // the app asks before it uses the camera, and works without it
        find(tag("noCamera"))
        rest(2500)
        shot("camera_question")
        tap(tag("noCamera"))
        val end = System.currentTimeMillis() + 9 * 60_000
        val seen = HashSet<Phase>()
        var early = false
        while (System.currentTimeMillis() < end) {
            val live = current()
            if (live == null || has(tag("finished"))) break
            if (seen.add(live)) {
                rest(1800)
                shot("live_${live.name.lowercase()}")
            }
            when (live) {
                Phase.WARM, Phase.COOL, Phase.REST -> if (has(tag("skip"), 2000)) runCatching { tap(tag("skip"), 1000) }
                Phase.DEMO, Phase.PRACTICE -> if (has(tag("ready"), 2000)) runCatching { tap(tag("ready"), 1000) }
                Phase.WORK -> if (has(tag("enterReps"), 1500)) {
                    if (!early) {
                        early = true
                        tap(tag("enterReps"))
                        find(tag("saveSet"))
                        while ((find(tag("repCount")).text.toIntOrNull() ?: 0) > 0) find(By.desc("One less")).click()
                        tap(tag("saveSet"))
                        assertTrue("A set without reps is refused", has(text("Enter how many you did."), 4000))
                        shot("no_reps")
                        device.pressBack()
                        rest(600)
                        assertTrue(state.run?.sets.isNullOrEmpty())
                    }
                    val i = state.run!!.item!!
                    rest((Proof.minSeconds(i.ex, i.target) + 4) * 1000L)
                    val before = sets()
                    tap(tag("enterReps"))
                    if (before == 0) shot("enter_reps")
                    tap(tag("saveSet"))
                    val patience = System.currentTimeMillis() + 25_000
                    while (sets() == before && System.currentTimeMillis() < patience) {
                        rest(500)
                        if (sets() == before && has(By.textStartsWith("That was very quick"))) {
                            rest(3000)
                            tap(tag("saveSet"))
                        }
                    }
                    assertEquals("One set is saved once", before + 1, sets())
                } else rest(1000)
                else -> rest(500)
            }
        }
        find(tag("finished"), 5000)
        rest(3500)
        shot("finished")
        find(text("Workout complete"))
        tap(reach(text("Just right")).let { text("Just right") })
        reach(tag("done"))
        shot("feedback")
        tap(tag("share"))
        rest(6000)
        shot("share")
        keep(File(app.cacheDir, "exports/fitx-streak.jpg"), "share_card")
        device.pressBack()
        if (!has(tag("done"), 4000)) device.pressBack()
        tap(tag("done"))
        find(By.textStartsWith("Finished:"), 15_000)
        rest(4000)
        shot("home_done")
        val s = state.sessions.single()
        assertTrue(s.complete)
        assertTrue(s.assigned)
        assertEquals(LocalDate.now().toString(), s.date)
        assertTrue(s.sets.none { it.source == Source.CAMERA })
        assertEquals(null, s.quality)
        assertTrue("The streak shows 1", words().contains("1"))
    }

    @Test fun c_every_screen_opens(): Unit = with(phone) {
        open()
        tap(By.textStartsWith("Finished:"), 30_000)
        find(text("Why this workout"))
        rest(700)
        shot("today_plan")
        device.pressBack()
        tap(tag("tab_TRAIN"))
        find(text("Exercise library"))
        rest(800)
        shot("training")
        assertTrue(has(text("Live AI trainer")))
        assertTrue(has(text("Video training")))
        type(By.clazz("android.widget.EditText"), "squat")
        rest(800)
        shot("search")
        reach(tag("exercise_squat"))
        tap(tag("exercise_squat"))
        find(text("Train with AI Coach"))
        rest(5000)
        shot("exercise")
        device.pressBack()
        tap(text("Muscle map"))
        rest(5000)
        tap(text("Chest").let { if (has(it, 1500)) it else By.textContains("chest") })
        rest(2500)
        shot("muscle_map")
        device.pressBack()
        tap(tag("tab_PROGRESS"))
        find(text("Progress"))
        rest(800)
        shot("progress")
        reach(text("Now and goal"))
        shot("progress_2")
        tap(text("Now and goal"))
        rest(5000)
        shot("now_and_goal")
        device.pressBack()
        reach(text("Badges"))
        shot("progress_3")
        tap(tag("tab_PROFILE"))
        find(text("My Studio"))
        rest(500)
        shot("profile")
        tap(text("My Studio"))
        find(text("Skin tone"))
        rest(4500)
        shot("studio_face")
        tap(text("Clothes"))
        rest(3500)
        shot("studio_clothes")
        tap(text("Gym"))
        tap(text("Neon"))
        rest(4500)
        shot("studio_gym")
        tap(text("Save"))
        rest(1200)
        device.pressBack()
        assertEquals("neon", state.settings.gym)
        tap(text("Coach voice and language"))
        rest(800)
        shot("voice")
        tap(text("తెలుగు").let { if (has(it, 1000)) it else By.textContains("Telugu") })
        rest(1500)
        shot("voice_telugu")
        tap(text("English"))
        rest(500)
        device.pressBack()
        tap(By.text("Privacy and data").also { reach(it) })
        rest(600)
        shot("privacy")
        tap(text("Read the privacy policy"))
        find(text("The short version"))
        shot("privacy_policy")
        device.pressBack()
        device.pressBack()
        tap(tag("tab_HOME"))
        find(By.textStartsWith("Finished:"))
        rest(4000)
        shot("home_neon")
        tap(By.desc("Ask the AI coach"))
        find(text("Why this workout?"))
        tap(text("How am I doing?"))
        rest(700)
        shot("coach")
        device.pressBack()
    }

    @Test fun d_the_camera_never_invents_reps(): Unit = with(phone) {
        open()
        tap(tag("tab_TRAIN"), 30_000)
        type(By.clazz("android.widget.EditText"), "squat")
        reach(tag("exercise_squat"))
        tap(tag("exercise_squat"))
        tap(text("Train with AI Coach"))
        if (has(tag("allowCamera"), 6000)) {
            tap(tag("allowCamera"))
            tap(
                By.res(
                    java.util.regex.Pattern.compile(
                        ".*permission_allow_foreground_only_button|.*permission_allow_button"
                    )
                ),
                8000
            )
        }
        rest(12_000)
        shot("camera_live")
        assertTrue(
            "The camera shows its status",
            has(By.textContains("Looking for you")) || has(By.textContains("Adjust position"))
        )
        tap(tag("startAnyway"))
        tap(tag("ready"))
        rest(1200)
        shot("practice")
        tap(tag("ready"))
        rest(20_000)
        shot("camera_empty_room")
        assertEquals("An empty room is never a rep", "0", find(tag("bigNumber")).text)
        assertTrue(state.run?.sets.isNullOrEmpty())
        device.pressBack()
        tap(tag("leave"))
        find(tag("tab_HOME"))
        rest(1500)
        assertEquals("No entry without work", 1, state.sessions.size)
    }

    @Test fun e_everything_is_still_there_after_a_restart(): Unit = with(phone) {
        val saved = runBlocking {
            val docs = Db.open(app).docs()
            docs.all("local")
        }
        assertEquals(1, saved.count { it.kind == "session" })
        assertTrue(saved.any { it.kind == "profile" })
        assertTrue(saved.any { it.kind == "schedule" })
        open()
        find(By.textStartsWith("Finished:"), 30_000)
        assertTrue(words().contains("1"))
        Unit
    }

    /** Needs the Firebase emulator on the computer; see tools/ci/phone_tests.sh. */
    @Test fun f_an_account_keeps_everything(): Unit = with(phone) {
        val email = "kumar${System.currentTimeMillis()}@example.com"
        val pass = "fit-secret-1"
        open()
        tap(tag("tab_PROFILE"), 30_000)
        tap(text("Save my progress"))
        type(tag("email"), email)
        type(tag("password"), pass)
        shot("sign_up")
        tap(tag("submit"))
        find(tag("tab_PROFILE"), 30_000)
        tap(tag("tab_PROFILE"))
        reach(text(email))
        assertTrue("The backup finishes", has(text("Everything is backed up"), 100_000))
        shot("backed_up")
        val uid = app.cloud.account.value!!.id
        assertEquals(uid, state.owner)
        assertEquals(1, state.sessions.size)
        assertTrue(
            cloudDocs(uid).containsAll(listOf("profile_me", "look_me", "settings_me", "session_${LocalDate.now()}"))
        )
        tap(text("Sign out").also { reach(it) })
        find(tag("start"), 20_000)
        assertEquals(null, state.profile)
        runBlocking { Db.open(app).docs().wipe(uid) } // like a new phone
        tap(text("I already have an account"))
        type(tag("email"), email)
        type(tag("password"), "wrong-password")
        tap(tag("submit"))
        find(text("The email or password is not right."))
        shot("wrong_password")
        type(tag("password"), pass)
        tap(tag("submit"))
        find(By.textStartsWith("Finished:"), 40_000)
        assertEquals("Kumar", state.profile?.name)
        assertEquals("neon", state.settings.gym)
        assertTrue("The streak came back", words().contains("1"))
        rest(3000)
        shot("restored")
        tap(tag("tab_PROFILE"))
        tap(text("Privacy and data").also { reach(it) })
        tap(text("Delete my account and data"))
        type(By.clazz("android.widget.EditText"), pass)
        shot("delete_account")
        tap(text("Delete for good"))
        find(tag("start"), 40_000)
        assertTrue("Nothing stays in the cloud", cloudDocs(uid).isEmpty())
        assertTrue(runBlocking { Db.open(app).docs().all(uid) }.isEmpty())
        assertEquals(null, app.cloud.account.value)
    }

    /** Reads the emulator's database with owner rights, past the app. */
    private fun cloudDocs(uid: String): List<String> {
        val project = com.google.firebase.FirebaseApp.getInstance().options.projectId
        val c = java.net.URL(
            "http://10.0.2.2:8080/v1/projects/$project/databases/(default)/documents/users/$uid/docs?pageSize=300"
        ).openConnection() as java.net.HttpURLConnection
        c.setRequestProperty("Authorization", "Bearer owner")
        val t = c.inputStream.bufferedReader().readText()
        return Regex("/docs/([^\"/]+)\"").findAll(t).map { it.groupValues[1] }.distinct().toList()
    }

    @Test fun g_the_reminder_only_comes_while_the_work_is_open(): Unit = with(phone) {
        val today = LocalDate.now()
        val center = app.getSystemService(android.app.NotificationManager::class.java)
        device.executeShellCommand("pm grant ${app.packageName} android.permission.POST_NOTIFICATIONS")
        center.cancelAll()

        fun remind() {
            val w = androidx.work.OneTimeWorkRequestBuilder<com.kopanathi.fitx.notify.ReminderWork>().build()
            val wm = androidx.work.WorkManager.getInstance(app)
            wm.enqueue(w)
            val end = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < end &&
                wm.getWorkInfoById(
                    w.id
                ).get()?.state?.isFinished != true
            ) {
                rest(300)
            }
            rest(1500)
        }
        runBlocking {
            app.loaded()
            app.store.load("local")
            app.store.wipe("local")
            app.store.profile(
                com.kopanathi.fitx.core.Profile(name = "Kumar", days = setOf(today.dayOfWeek)),
                today.toString()
            )
            app.store.settings { it.copy(remind = true) }
        }
        remind()
        assertEquals(1, center.activeNotifications.size)
        device.openNotification()
        rest(1500)
        shot("reminder")
        device.pressBack()
        center.cancelAll()
        runBlocking {
            app.store.finish(
                com.kopanathi.fitx.core.Session(
                    id = today.toString(), date = today.toString(), assigned = true, title = "Test",
                    sets = listOf(
                        com.kopanathi.fitx.core.SetLog("squat", 1, 8, 8, Source.MANUAL, 20)
                    ),
                    plannedSets = 1, activeSeconds = 60, complete = true, effort = null, pain = emptySet(), finishedAt = System.currentTimeMillis(),
                    planned = listOf(
                        "squat"
                    )
                )
            )
        }
        remind()
        assertEquals("No reminder after the workout", 0, center.activeNotifications.size)
        runBlocking { app.store.settings { it.copy(remind = false) } }
    }

    private fun sets() = state.run?.sets?.size ?: state.sessions.lastOrNull()?.sets?.size ?: 0

    private fun current(): Phase? = state.run?.phase
}
