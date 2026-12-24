package com.kopanathi.fitx

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.kopanathi.fitx.core.Phase
import com.kopanathi.fitx.core.Source
import com.kopanathi.fitx.data.Db
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** One whole workout on a phone, from the first screen to the streak. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class WorkoutTest {
    private val phone = Phone()
    private val state get() = phone.app.store.state.value

    @Test fun a_new_person_gets_a_plan(): Unit = with(phone) {
        runBlocking { app.loaded(); app.store.wipe(app.store.state.value.owner) }
        open(); find(tag("start"), 40_000); rest(9000); shot("welcome")
        tap(tag("start")); type(tag("name"), "Kumar"); shot("about_you"); tap(tag("next"))
        find(text("Your height and weight")); rest(3500); shot("height_weight"); tap(tag("next"))
        find(text("Which is closest to you now?")); rest(1200); shot("body_now"); tap(tag("next"))
        find(text("What are you working towards?")); rest(3500); shot("body_goal"); tap(tag("next"))
        find(text("Pick your goals")); shot("goals"); tap(tag("next"))
        find(text("How do you train?")); tap(By.text("10 min").also { reach(it) }); shot("how"); tap(tag("next"))
        find(text("Which days suit you?")); val today = LocalDate.now().dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH); if (!find(text(today)).isSelected && find(text(today)).parent?.isSelected != true) tap(text(today)); rest(500); shot("days"); tap(tag("next"))
        find(By.textStartsWith("Your plan is ready")); shot("plan_ready"); tap(tag("next"))
        find(tag("startWorkout"), 20_000); rest(4500); shot("home")
        assertEquals("Kumar", state.profile?.name); assertEquals(10, state.profile?.minutes); assertTrue(LocalDate.now().dayOfWeek in state.profile!!.days)
        assertEquals("0", words().first { it == "0" })
    }

    @Test fun b_the_workout_must_really_be_done(): Unit = with(phone) {
        open(); tap(tag("startWorkout"), 30_000)
        // the app asks before it uses the camera, and works without it
        find(tag("noCamera")); rest(2500); shot("camera_question"); tap(tag("noCamera"))
        val end = System.currentTimeMillis() + 9 * 60_000; val seen = HashSet<Phase>(); var early = false
        while (System.currentTimeMillis() < end) {
            val live = current(); if (live == null || has(tag("finished"))) break
            if (seen.add(live)) { rest(1800); shot("live_${live.name.lowercase()}") }
            when (live) {
                Phase.WARM, Phase.COOL, Phase.REST -> if (has(tag("skip"), 2000)) runCatching { tap(tag("skip"), 1000) }
                Phase.DEMO, Phase.PRACTICE -> if (has(tag("ready"), 2000)) runCatching { tap(tag("ready"), 1000) }
                Phase.WORK -> if (has(tag("enterReps"), 1500)) {
                    if (!early) { early = true; tap(tag("enterReps")); tap(tag("saveSet")); assertTrue("A set saved after one second must be refused", has(By.textStartsWith("That was very quick"), 4000)); shot("too_quick"); device.pressBack(); assertTrue(state.run?.sets.isNullOrEmpty()) }
                    rest(17_000); val before = sets(); tap(tag("enterReps")); if (before == 0) shot("enter_reps"); tap(tag("saveSet")); rest(800); assertEquals("One set is saved once", before + 1, maxOf(sets(), before + if (has(tag("finished"))) 1 else 0))
                } else rest(1000)
                else -> rest(500)
            }
        }
        find(tag("finished"), 5000); rest(3500); shot("finished"); find(text("Workout complete"))
        tap(reach(text("Just right")).let { text("Just right") }); reach(tag("done")); shot("feedback"); tap(tag("done"))
        find(By.textStartsWith("Finished:"), 15_000); rest(4000); shot("home_done")
        val s = state.sessions.single(); assertTrue(s.complete); assertTrue(s.assigned); assertEquals(LocalDate.now().toString(), s.date); assertTrue(s.sets.none { it.source == Source.CAMERA }); assertEquals(null, s.quality)
        assertTrue("The streak shows 1", words().contains("1"))
    }

    @Test fun c_every_screen_opens(): Unit = with(phone) {
        open(); find(tag("tab_TRAIN"), 30_000); tap(tag("tab_TRAIN")); find(text("Exercise library")); rest(800); shot("training"); assertTrue(has(text("Live AI trainer"))); assertTrue(has(text("Video training")))
        type(By.clazz("android.widget.EditText"), "squat"); rest(800); shot("search"); reach(tag("exercise_squat")); tap(tag("exercise_squat")); find(text("Train with AI Coach")); rest(5000); shot("exercise"); device.pressBack()
        tap(text("Muscle map")); rest(5000); tap(text("Chest").let { if (has(it, 1500)) it else By.textContains("chest") }); rest(2500); shot("muscle_map"); device.pressBack()
        tap(tag("tab_PROGRESS")); find(text("Progress")); rest(800); shot("progress"); reach(text("Now and goal")); shot("progress_2"); tap(text("Now and goal")); rest(5000); shot("now_and_goal"); device.pressBack(); reach(text("Badges")); shot("progress_3")
        tap(tag("tab_PROFILE")); find(text("My Studio")); rest(500); shot("profile"); tap(text("My Studio")); find(text("Skin tone")); rest(4500); shot("studio_face"); tap(text("Clothes")); rest(3500); shot("studio_clothes"); tap(text("Gym")); tap(text("Neon")); rest(4500); shot("studio_gym"); tap(text("Save")); rest(1200); device.pressBack()
        assertEquals("neon", state.settings.gym); tap(text("Coach voice and language")); rest(800); shot("voice"); tap(text("తెలుగు").let { if (has(it, 1000)) it else By.textContains("Telugu") }); rest(1500); shot("voice_telugu"); tap(text("English")); rest(500); device.pressBack()
        tap(By.text("Privacy and data").also { reach(it) }); rest(600); shot("privacy"); device.pressBack(); tap(tag("tab_HOME")); find(By.textStartsWith("Finished:")); rest(4000); shot("home_neon"); tap(By.desc("Ask the AI coach")); find(text("Why this workout?")); tap(text("How am I doing?")); rest(700); shot("coach"); device.pressBack()
    }

    @Test fun d_the_camera_never_invents_reps(): Unit = with(phone) {
        open(); tap(tag("tab_TRAIN"), 30_000); type(By.clazz("android.widget.EditText"), "squat"); reach(tag("exercise_squat")); tap(tag("exercise_squat")); tap(text("Train with AI Coach"))
        if (has(tag("allowCamera"), 6000)) { tap(tag("allowCamera")); tap(By.res(java.util.regex.Pattern.compile(".*permission_allow_foreground_only_button|.*permission_allow_button")), 8000) }
        rest(12_000); shot("camera_live"); assertTrue("The camera shows its status", has(By.textContains("Looking for you")) || has(By.textContains("Adjust position")))
        tap(tag("startAnyway")); tap(tag("ready")); rest(1200); shot("practice"); tap(tag("ready")); rest(20_000); shot("camera_empty_room")
        assertEquals("An empty room is never a rep", "0", find(tag("bigNumber")).text); assertTrue(state.run?.sets.isNullOrEmpty())
        device.pressBack(); tap(text("Save and leave")); find(tag("tab_HOME")); rest(1500); assertEquals("No entry without work", 1, state.sessions.size)
    }

    @Test fun e_everything_is_still_there_after_a_restart(): Unit = with(phone) {
        val saved = runBlocking { val docs = Db.open(app).docs(); docs.all("local") }
        assertEquals(1, saved.count { it.kind == "session" }); assertTrue(saved.any { it.kind == "profile" }); assertTrue(saved.any { it.kind == "schedule" }); open(); find(By.textStartsWith("Finished:"), 30_000); assertTrue(words().contains("1")); Unit
    }

    private fun sets() = state.run?.sets?.size ?: state.sessions.lastOrNull()?.sets?.size ?: 0
    private fun current(): Phase? = state.run?.phase
}
