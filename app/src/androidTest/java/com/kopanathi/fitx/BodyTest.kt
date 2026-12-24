package com.kopanathi.fitx

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.kopanathi.fitx.camera.PoseFinder
import com.kopanathi.fitx.core.Body
import com.kopanathi.fitx.core.Item
import com.kopanathi.fitx.core.Phase
import com.kopanathi.fitx.core.Profile
import com.kopanathi.fitx.core.Source
import com.kopanathi.fitx.core.Watcher
import com.kopanathi.fitx.core.Workout
import com.kopanathi.fitx.ui.Model
import com.kopanathi.fitx.ui.Route
import com.kopanathi.fitx.ui.Skeleton
import java.time.LocalDate
import java.util.Optional
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** The body tracker that ships in the app watches filmed exercises on a real Android system. The films show the 3D person as a phone camera would see them. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BodyTest {
    private val phone = Phone()

    private fun film(name: String, each: (Bitmap, Long) -> Unit) {
        val r = MediaMetadataRetriever()
        InstrumentationRegistry.getInstrumentation().context.assets.openFd("films/$name.mp4").use {
            r.setDataSource(it.fileDescriptor, it.startOffset, it.length)
        }
        val n = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)!!.toInt()
        for (i in -12 until n) {
            each(
                r.getFrameAtIndex(maxOf(i, 0))!!.copy(Bitmap.Config.ARGB_8888, false),
                3000L + i * 100L
            )
        }
        r.release()
    }

    private fun watch(name: String): List<Pair<Long, Body?>> {
        val seen = LinkedBlockingQueue<Optional<Body>>()
        val f =
            PoseFinder(phone.app, RunningMode.LIVE_STREAM, { r, w, h ->
                seen.put(Optional.ofNullable(PoseFinder.body(r, w, h, r.timestampMs())))
            })
        assertTrue("The tracker starts", f.open(gpu = false))
        val out = ArrayList<Pair<Long, Body?>>()
        film(name) { b, ms ->
            f.live(b, ms)
            out += ms to (
                seen.poll(
                    8,
                    TimeUnit.SECONDS
                ) ?: throw AssertionError("No answer from the tracker")
                ).orElse(null)
        }
        f.close()
        return out
    }

    @Test fun a_the_tracker_counts_real_pictures() {
        val problems = ArrayList<String>()
        for ((name, id, want) in listOf(
            Triple("squat_side", "squat", 3),
            Triple("squat_front", "squat", 3),
            Triple("pushup", "pushup", 3),
            Triple("curl", "curl", 3),
            Triple("squat_half", "squat", 0)
        )) {
            val t0 = System.currentTimeMillis()
            val w = Watcher(id)
            val l = watch(name)
            l.forEach { (ms, b) -> w.see(b, ms) }
            val line = "$name: ${w.reps} reps of $want, body seen in ${l.count {
                it.second != null
            }} of ${l.size} pictures, form ${w.quality}, ${(System.currentTimeMillis() - t0) / l.size} ms per picture"
            android.util.Log.i("FitXBody", line)
            if (w.reps != want) problems += line
        }
        val w = Watcher("plank")
        watch("plank").forEach { (ms, b) -> w.see(b, ms) }
        android.util.Log.i("FitXBody", "plank: held ${w.holdMs} ms")
        if (w.holdMs < 3500) problems += "plank held ${w.holdMs}"
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun b_a_camera_workout_reaches_the_streak() {
        val squat = watch("squat_front").map { it.second }
        val push = watch("pushup").map { it.second }
        val today = LocalDate.now()
        runBlocking {
            phone.app.loaded()
            val s = phone.app.store
            s.wipe(s.state.value.owner)
            s.profile(Profile(name = "Kumar", days = setOf(today.dayOfWeek)), today.toString())
        }
        ActivityScenario.launch(MainActivity::class.java).use { scene ->
            var m: Model? = null
            scene.onActivity { m = ViewModelProvider(it)[Model::class.java] }
            val live = m!!.live
            val w =
                Workout(
                    today.toString(),
                    "Camera check",
                    emptyList(),
                    listOf(Item("squat", 1, 3, 20), Item("pushup", 1, 3, 20)),
                    emptyList(),
                    listOf("Test"),
                    assigned = true
                )
            phone.find(phone.tag("startWorkout"), 30_000)
            scene.onActivity {
                live.begin(w, camera = true, hour = 10)
                m!!.go(Route.LiveScreen(false))
            }
            val end = System.currentTimeMillis() + 150_000
            var i = 0
            val shots = HashSet<String>()
            while (System.currentTimeMillis() < end) {
                val u = live.ui.value
                val r = u.run ?: break
                if (r.phase == Phase.DONE) break
                if (r.phase == Phase.DEMO || r.phase == Phase.REST) {
                    scene.onActivity { live.next() }
                    i = 0
                    Thread.sleep(300)
                    continue
                }
                val f = if (r.item?.id == "pushup") push else squat
                live.onBody(f[i++ % f.size], System.currentTimeMillis())
                if (u.reps == 2 && shots.add(r.item!!.id)) phone.shot("camera_${r.item!!.id}")
                Thread.sleep(95)
            }
            val r = live.ui.value.run!!
            assertEquals("sets ${r.sets}", Phase.DONE, r.phase)
            assertTrue(r.sets.all { it.source == Source.CAMERA && it.done == 3 })
            assertEquals(2, r.sets.size)
            phone.find(phone.tag("finished"))
            phone.find(By.text("Workout complete"))
            phone.rest(2500)
            phone.shot("camera_finished")
            val s = phone.app.store.state.value.sessions.single()
            assertTrue(s.complete)
            assertEquals(6, s.cameraReps)
            assertTrue("form ${s.quality}", (s.quality ?: 0) >= 70)
            phone.tap(phone.tag("done"))
            phone.find(By.textStartsWith("Finished:"), 15_000)
        }
    }

    @Test fun c_the_drawn_joints_sit_on_the_body() {
        var squat: Bitmap? = null
        film("squat_side") { b, ms -> if (ms == 5200L) squat = b }
        val finder = PoseFinder(phone.app, RunningMode.IMAGE)
        assertTrue(finder.open(gpu = false))
        val body = finder.still(squat!!)
        finder.close()
        assertTrue("The tracker finds the person", body != null)
        ActivityScenario.launch(MainActivity::class.java).use { scene ->
            scene.onActivity { a ->
                a.setContent {
                    Box(Modifier.fillMaxSize()) {
                        Image(squat!!.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Skeleton(body, mirror = false, on = true)
                    }
                }
            }
            phone.rest(2500)
            phone.shot("skeleton")
        }
    }
}
