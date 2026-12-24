package com.kopanathi.fitx

import com.kopanathi.fitx.core.*
import java.util.zip.GZIPInputStream
import org.junit.Assert.*
import org.junit.Test

/** Films of the 3D trainer, seen through a virtual phone camera with realistic noise, go through the real rep counter. */
@Suppress("UNCHECKED_CAST")
class CameraTest {
    private val data = Json.map(
        GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("poses.json.gz")).bufferedReader().readText()
    )
    private val idx = data.list("points").map { (it as Number).toInt() }

    private class Film(val id: String, val view: String, val reps: Int, val limit: Double, val frames: List<Body>)

    private val films = data.list("films").map { f ->
        f as Map<String, Any?>
        Film(
            f.str("id")!!,
            f["view"].toString(),
            f.int("reps")!!,
            f.dbl("limit")!!,
            f.list("frames").map { fr ->
                fr as List<Any?>
                val pts = Array(33) { Pt(0f, 0f, 0f) }
                (fr[1] as List<List<Number>>).forEachIndexed { i, q ->
                    pts[idx[i]] = Pt(
                        q[0].toFloat(),
                        q[1].toFloat(),
                        q[2].toFloat(),
                        q[3].toFloat(),
                        q[4].toFloat(),
                        q[5].toFloat()
                    )
                }
                Body(pts.toList(), (fr[0] as Number).toLong(), f.dbl("aspect")!!.toFloat())
            }
        )
    }

    /** What Google's body model really answered when it looked at filmed exercises (tools/character/film_people.py): different bodies, clothes, rooms, light and camera heights. */
    private class Seen(
        val id: String,
        val kind: String,
        val name: String,
        val reps: Int,
        val frames: List<Pair<Long, Body?>>
    )

    private val tracker by lazy {
        val d = Json.map(
            GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("tracker.json.gz")).bufferedReader().readText()
        )
        val at = d.list("points").map { (it as Number).toInt() }
        d.list("films").map { x ->
            val f = x as Map<String, Any?>
            val raw = f.list("frames").map { fr ->
                val a = fr as List<Any?>
                (a[0] as Number).toLong() to (a[1] as List<List<Number>>?)
            }
            val still = (0 until 12).map {
                it * 100L to raw[0].second
            } + raw.map { it.first + 1200 to it.second } // people stand ready for a moment first
            Seen(
                f.str("id")!!,
                f.str("kind")!!,
                f.str("name")!!,
                f.int("reps")!!,
                still.map { (ms, l) ->
                    ms to l?.let {
                        val pts = Array(33) { Pt(0f, 0f, 0f) }
                        l.forEachIndexed { i, q ->
                            pts[at[i]] = Pt(
                                q[0].toFloat(),
                                q[1].toFloat(),
                                q[2].toFloat(),
                                q[3].toFloat(),
                                q[4].toFloat(),
                                q[5].toFloat()
                            )
                        }
                        Body(pts.toList(), ms, f.dbl("aspect")!!.toFloat())
                    }
                }
            )
        }
    }

    private fun watch(f: Seen, id: String = f.id) =
        Watcher(id).also { w -> f.frames.forEach { (ms, b) -> w.see(b, 10_000 + ms) } }

    @Test fun theRealTrackerCountsEveryRep() {
        val wrong = tracker.filter {
            it.kind in setOf("full", "hard") && it.id in Trackers.reps && it.frames.any { f -> f.second != null }
        }.mapNotNull { f ->
            val w = watch(f)
            val want = if (f.id == "high_knees") f.reps * 2 else f.reps
            if (w.reps != want || (w.quality ?: 0) < 80) "${f.name}: ${w.reps} of $want, form ${w.quality}" else null
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Body points of real people, taken from public test clips (see CREDITS.md). */
    @Test fun realPeopleAreCountedRight() {
        fun squats(name: String) = watch(tracker.first { it.name == name }, "squat")
        val person = squats("person_squats")
        assertEquals(2, person.reps)
        assertTrue("form ${person.quality}", (person.quality ?: 0) >= 80)
        assertEquals("a photo of a squat is not a squat", 0, squats("person_photo").reps)
        assertEquals("dancing is not squatting", 0, squats("person_dancing").reps)
    }

    @Test fun theRealTrackerRefusesHalfReps() {
        val wrong = tracker.filter { it.kind == "half" }.mapNotNull { f ->
            val w = watch(f)
            if (w.reps != 0) "${f.name}: ${w.reps}" else null
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun theRealTrackerTimesHolds() {
        for (id in listOf("plank", "wall_sit")) {
            val f = tracker.first { it.id == id }
            assertTrue("$id ${watch(f).holdMs}", watch(f).holdMs > f.frames.last().first * .85)
        }
    }

    @Test fun marchingAndTalkingAreNotExercises() {
        fun count(name: String) =
            Trackers.reps.keys.filter { watch(tracker.first { f -> f.name == name }, it).reps > 0 }.toSet()
        assertEquals(emptySet<String>(), count("explain__0.12__other"))
        assertEquals(setOf("high_knees"), count("march__0.12__other"))
        assertEquals(emptySet<String>(), count("march__1.45__other"))
        assertTrue(count("forward_fold__1.45__other").all { it in setOf("hip_hinge", "romanian_deadlift") })
        assertTrue(count("arm_circles__0.12__other").all { it == "shoulder_press" })
    }

    private fun run(f: Film, id: String = f.id): Pair<Watcher, List<View>> {
        val w = Watcher(id)
        return w to f.frames.map { w.see(it, 10_000 + it.timeMs) }
    }

    @Test fun fullRepsAreCounted() {
        val wrong = ArrayList<String>()
        for (f in films.filter { it.limit == 1.0 && Trackers.reps.containsKey(it.id) }) {
            val (w, v) = run(f)
            val want = if (f.id == "high_knees") f.reps * 2 else f.reps
            if (w.reps != want) wrong += "${f.id}/${f.view}: ${w.reps} of $want (${v.map {
                it.setup
            }.groupingBy { it }.eachCount()}, depth ${"%.2f".format(v.maxOf { it.depth })})"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun halfRepsAreNeverCounted() {
        val wrong = films.filter { it.limit < 1.0 }.mapNotNull { f ->
            val (w, v) = run(f)
            if (w.reps != 0) "${f.id}/${f.view}: ${w.reps}, depth ${v.maxOf { it.depth }}" else null
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun halfRepsGetAHint() {
        val f = films.first { it.id == "squat" && it.view == "side" && it.limit < 1 }
        val (_, v) = run(f)
        assertTrue(v.any { it.partial })
        assertTrue(v.any { it.cue == Cue.DEEPER })
    }

    @Test fun standingStillCountsNothing() {
        for (f in films.filter {
            it.id == "idle"
        }) {
            for (id in Trackers.reps.keys) assertEquals("$id/${f.view}", 0, run(f, id).first.reps)
        }
    }

    @Test fun cleanRepsScoreWellAndGetNoWrongCorrections() {
        val bad = films.filter { it.limit == 1.0 && Trackers.reps.containsKey(it.id) }.mapNotNull { f ->
            val (w, v) = run(f)
            val cues = v.mapNotNull { it.cue }.filter { it != Cue.SLOWER }
            if (cues.isNotEmpty() || (w.quality ?: 0) < 80) "${f.id}/${f.view}: ${w.quality} $cues" else null
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun holdsOnlyRunInTheRightPosition() {
        val plank = films.first { it.id == "plank" }
        val (w, v) = run(plank)
        assertTrue("held ${w.holdMs}", w.holdMs > plank.frames.last().timeMs * .85)
        assertTrue(v.none { it.cue != null })
        val idle = films.first { it.id == "idle" && it.view == "side" }
        assertEquals(0L, run(idle, "plank").first.holdMs)
        assertEquals(0L, run(idle, "wall_sit").first.holdMs)
        assertTrue(run(films.first { it.id == "wall_sit" }).first.holdMs > 4000)
    }

    @Test fun nobodyInThePictureStopsEverything() {
        val w = Watcher("squat")
        repeat(40) {
            val v = w.see(null, 1000L + it * 80)
            assertFalse(v.tracking)
            assertNull(v.quality)
        }
        assertEquals(Setup.NOBODY, w.see(null, 9000).setup)
        assertEquals(0, w.reps)
    }

    @Test fun hiddenLegsPauseSquats() {
        val f = films.first { it.id == "squat" && it.view == "front" && it.limit == 1.0 }
        val w = Watcher("squat")
        var last: View? = null
        for (b in f.frames) {
            last = w.see(
                Body(
                    b.p.mapIndexed { i, q ->
                        if (i >= 25) Pt(q.x, q.y, .1f, q.wx, q.wy, q.wz) else q
                    },
                    b.timeMs,
                    b.aspect
                ),
                10_000 + b.timeMs
            )
        }
        assertEquals(0, w.reps)
        assertFalse(last!!.tracking)
        assertEquals(Setup.SHOW_LEGS, last!!.setup)
    }

    @Test fun wrongViewAsksToTurn() {
        val front = films.first { it.id == "idle" && it.view == "front" }
        assertEquals(Setup.TURN_SIDE, run(front, "pushup").second.last().setup)
        val side = films.first { it.id == "idle" && it.view == "side" }
        assertEquals(Setup.FACE_ME, run(side, "lateral_raise").second.last().setup)
    }

    @Test fun aGapInTrackingDoesNotInventReps() {
        val f = films.first { it.id == "squat" && it.view == "side" && it.limit == 1.0 }
        val w = Watcher("squat")
        f.frames.forEachIndexed { i, b -> w.see(if (i % 14 in 5..11) null else b, 10_000 + b.timeMs) }
        assertTrue("counted ${w.reps}", w.reps <= f.reps)
    }

    @Test fun saggingHipsAreNoticedOnce() {
        val f = films.first { it.id == "pushup" && it.limit == 1.0 }
        val w = Watcher("pushup")
        val cues = f.frames.mapNotNull { b ->
            val p = b.p.toMutableList()
            for (i in 23..24) p[i] = Pt(p[i].x, p[i].y + .10f, p[i].seen, p[i].wx, p[i].wy + .1f, p[i].wz)
            w.see(Body(p, b.timeMs, b.aspect), 10_000 + b.timeMs).cue
        }
        assertTrue("$cues", Cue.HIPS_UP in cues)
        assertTrue("repeats too often: $cues", cues.count { it == Cue.HIPS_UP } <= 1 + f.frames.last().timeMs / 9000)
        assertTrue((w.quality ?: 100) < 90)
    }
}
