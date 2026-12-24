package com.kopanathi.fitx

import com.kopanathi.fitx.core.*
import org.junit.Assert.*
import org.junit.Test
import java.util.zip.GZIPInputStream

/** Films of the 3D trainer, seen through a virtual phone camera with realistic noise, go through the real rep counter. */
@Suppress("UNCHECKED_CAST")
class CameraTest {
    private val data = Json.map(GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("poses.json.gz")).bufferedReader().readText()); private val idx = data.list("points").map { (it as Number).toInt() }
    private class Film(val id: String, val view: String, val reps: Int, val limit: Double, val frames: List<Body>)
    private val films = data.list("films").map { f -> f as Map<String, Any?>; Film(f.str("id")!!, f["view"].toString(), f.int("reps")!!, f.dbl("limit")!!, f.list("frames").map { fr -> fr as List<Any?>; val pts = Array(33) { Pt(0f, 0f, 0f) }
        (fr[1] as List<List<Number>>).forEachIndexed { i, q -> pts[idx[i]] = Pt(q[0].toFloat(), q[1].toFloat(), q[2].toFloat(), q[3].toFloat(), q[4].toFloat(), q[5].toFloat()) }; Body(pts.toList(), (fr[0] as Number).toLong(), f.dbl("aspect")!!.toFloat()) }) }
    private fun run(f: Film, id: String = f.id): Pair<Watcher, List<View>> { val w = Watcher(id); return w to f.frames.map { w.see(it, 10_000 + it.timeMs) } }

    @Test fun fullRepsAreCounted() { val wrong = ArrayList<String>()
        for (f in films.filter { it.limit == 1.0 && Trackers.reps.containsKey(it.id) }) { val (w, v) = run(f); val want = if (f.id == "high_knees") f.reps * 2 else f.reps; if (w.reps != want) wrong += "${f.id}/${f.view}: ${w.reps} of $want (${v.map { it.setup }.groupingBy { it }.eachCount()}, depth ${"%.2f".format(v.maxOf { it.depth })})" }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty()) }
    @Test fun halfRepsAreNeverCounted() { val wrong = films.filter { it.limit < 1.0 }.mapNotNull { f -> val (w, v) = run(f); if (w.reps != 0) "${f.id}/${f.view}: ${w.reps}, depth ${v.maxOf { it.depth }}" else null }; assertTrue(wrong.joinToString("\n"), wrong.isEmpty()) }
    @Test fun halfRepsGetAHint() { val f = films.first { it.id == "squat" && it.view == "side" && it.limit < 1 }; val (_, v) = run(f); assertTrue(v.any { it.partial }); assertTrue(v.any { it.cue == Cue.DEEPER }) }
    @Test fun standingStillCountsNothing() { for (f in films.filter { it.id == "idle" }) for (id in Trackers.reps.keys) assertEquals("$id/${f.view}", 0, run(f, id).first.reps) }
    @Test fun cleanRepsScoreWellAndGetNoWrongCorrections() { val bad = films.filter { it.limit == 1.0 && Trackers.reps.containsKey(it.id) }.mapNotNull { f -> val (w, v) = run(f); val cues = v.mapNotNull { it.cue }.filter { it != Cue.SLOWER }; if (cues.isNotEmpty() || (w.quality ?: 0) < 80) "${f.id}/${f.view}: ${w.quality} $cues" else null }; assertTrue(bad.joinToString("\n"), bad.isEmpty()) }
    @Test fun holdsOnlyRunInTheRightPosition() { val plank = films.first { it.id == "plank" }; val (w, v) = run(plank); assertTrue("held ${w.holdMs}", w.holdMs > plank.frames.last().timeMs * .85); assertTrue(v.none { it.cue != null }); val idle = films.first { it.id == "idle" && it.view == "side" }; assertEquals(0L, run(idle, "plank").first.holdMs); assertEquals(0L, run(idle, "wall_sit").first.holdMs); assertTrue(run(films.first { it.id == "wall_sit" }).first.holdMs > 4000) }
    @Test fun nobodyInThePictureStopsEverything() { val w = Watcher("squat"); repeat(40) { val v = w.see(null, 1000L + it * 80); assertFalse(v.tracking); assertNull(v.quality) }; assertEquals(Setup.NOBODY, w.see(null, 9000).setup); assertEquals(0, w.reps) }
    @Test fun hiddenLegsPauseSquats() { val f = films.first { it.id == "squat" && it.view == "front" && it.limit == 1.0 }; val w = Watcher("squat"); var last: View? = null
        for (b in f.frames) last = w.see(Body(b.p.mapIndexed { i, q -> if (i >= 25) Pt(q.x, q.y, .1f, q.wx, q.wy, q.wz) else q }, b.timeMs, b.aspect), 10_000 + b.timeMs); assertEquals(0, w.reps); assertFalse(last!!.tracking); assertEquals(Setup.SHOW_LEGS, last!!.setup) }
    @Test fun wrongViewAsksToTurn() { val front = films.first { it.id == "idle" && it.view == "front" }; assertEquals(Setup.TURN_SIDE, run(front, "pushup").second.last().setup); val side = films.first { it.id == "idle" && it.view == "side" }; assertEquals(Setup.FACE_ME, run(side, "lateral_raise").second.last().setup) }
    @Test fun aGapInTrackingDoesNotInventReps() { val f = films.first { it.id == "squat" && it.view == "side" && it.limit == 1.0 }; val w = Watcher("squat"); f.frames.forEachIndexed { i, b -> w.see(if (i % 14 in 5..11) null else b, 10_000 + b.timeMs) }; assertTrue("counted ${w.reps}", w.reps <= f.reps) }
    @Test fun saggingHipsAreNoticedOnce() { val f = films.first { it.id == "pushup" && it.limit == 1.0 }; val w = Watcher("pushup"); val cues = f.frames.mapNotNull { b -> val p = b.p.toMutableList(); for (i in 23..24) p[i] = Pt(p[i].x, p[i].y + .10f, p[i].seen, p[i].wx, p[i].wy + .1f, p[i].wz); w.see(Body(p, b.timeMs, b.aspect), 10_000 + b.timeMs).cue }
        assertTrue("$cues", Cue.HIPS_UP in cues); assertTrue("repeats too often: $cues", cues.count { it == Cue.HIPS_UP } <= 1 + f.frames.last().timeMs / 9000); assertTrue((w.quality ?: 100) < 90) }
}
