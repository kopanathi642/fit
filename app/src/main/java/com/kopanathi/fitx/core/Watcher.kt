package com.kopanathi.fitx.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/** One Euro filter: steady when still, quick when moving. */
class Smooth(private val minCut: Double = 1.6, private val beta: Double = .035) {
    private var x = Double.NaN
    private var dx = 0.0
    private var t = 0L

    private fun a(cut: Double, dt: Double) = 1 / (1 + 1 / (2 * PI * cut) / dt)

    fun add(v: Double, ms: Long): Double {
        if (x.isNaN() || ms - t > 700) {
            x = v
            dx = 0.0
            t = ms
            return v
        }
        val dt = ((ms - t).coerceAtLeast(1)) / 1000.0
        t = ms
        val d = (v - x) / dt
        dx += a(1.0, dt) * (d - dx)
        x += a(minCut + beta * abs(dx), dt) * (v - x)
        return x
    }

    fun reset() {
        x = Double.NaN
    }
}

data class View(
    val setup: Setup,
    val reps: Int,
    val holdMs: Long,
    val depth: Double,
    val cue: Cue?,
    val fixed: Cue?,
    val partial: Boolean,
    val newRep: Boolean,
    val quality: Int?,
    val tracking: Boolean
)

/**
 * Watches one set. It counts a rep only when a real body goes through the full range and comes back,
 * and it stops judging as soon as it cannot see the body well enough.
 */
class Watcher(val exercise: String) {
    private val tr = Trackers.reps[exercise]
    private val ho = Trackers.holds[exercise]
    val need = tr?.need ?: ho?.need ?: Need.ANY

    private class Side {
        val f = Smooth()
        var low = false
        var armed = false
        var max = 0.0
        var since = 0L
        var lowAt = 0L
        var cues = HashSet<Cue>()
    }

    private val sides = if (tr?.eachSide == true) listOf(Side(), Side()) else listOf(Side())
    var reps = 0
        private set
    var holdMs = 0L
        private set
    private var last = 0L
    private var goodSince = 0L
    private var lostSince = 0L
    private var awaySince = 0L
    private val badSince = HashMap<Cue, Long>()
    private val saidAt = HashMap<Cue, Long>()
    private var anyAt = -99_999L
    private var lastCue: Cue? = null
    private var lastCueAt = 0L
    private val scores = ArrayList<Int>()
    private val holdSmooth = Smooth()
    var judged = 0
        private set
    private var badFrames = 0
    private var setup = Setup.NOBODY
    private var setupVote = 0
    private var pendingSetup = Setup.NOBODY

    /** Null until something was really measured. */
    val quality: Int? get() = if (ho != null) (
        if (judged < 20) null else (100 - badFrames * 100.0 / judged).roundToInt().coerceIn(
            0,
            100
        )
        ) else scores.takeIf {
        it.isNotEmpty()
    }?.average()?.roundToInt()

    /** Seen from the side, the far arm and leg are hidden behind the body, so only the near side has to be clear. */
    private fun visible(b: Body, pts: IntArray): Boolean {
        if (need == Need.FRONT || need == Need.ANY && b.facing > .5) return pts.all { b.ok(it, .5f) }
        val mine = pts.filter { (it % 2 == 1) == b.left }
        return mine.all { b.ok(it, .5f) }
    }

    private fun check(b: Body?): Setup {
        if (b == null ||
            (
                listOf(Body.L_SHOULDER, Body.R_SHOULDER, Body.L_HIP, Body.R_HIP).count {
                    b.ok(it, .5f)
                } < 2
                )
        ) return Setup.NOBODY
        val pts = tr?.points ?: ho?.points ?: return Setup.NOBODY
        val ys = b.p.filter { it.seen > .5f }.map { it.y }
        val xs = b.p.filter { it.seen > .5f }.map { it.x }
        if (!visible(b, pts)) {
            val out = pts.map { b.p[it] }.any { it.y > 1.0f || it.y < 0f || it.x < 0f || it.x > 1f }
            if (ys.isNotEmpty() && ys.max() - ys.min() > .86f || out) return Setup.STEP_BACK
            val legs = pts.filter { it >= Body.L_HIP }.count { b.ok(it, .5f) }
            val arms = pts.filter { it < Body.L_HIP }.count { b.ok(it, .5f) }
            return if (legs * 1.0 / maxOf(
                    1,
                    pts.count {
                        it >= Body.L_HIP
                    }
                ) < arms * 1.0 / maxOf(1, pts.count { it < Body.L_HIP })
            ) Setup.SHOW_LEGS else Setup.SHOW_ARMS
        }
        if (maxOf(ys.max() - ys.min(), (xs.max() - xs.min()) * b.aspect) < .26f) return Setup.COME_CLOSER
        if (need == Need.SIDE && b.facing > .62 && b.lean < 40) return Setup.TURN_SIDE
        if (need == Need.FRONT && b.facing < .34) return Setup.FACE_ME
        return Setup.GOOD
    }

    fun see(b: Body?, now: Long): View {
        val raw = check(b)
        if (raw == pendingSetup) setupVote++ else {
            pendingSetup = raw
            setupVote = 1
        }
        if (raw == Setup.GOOD) {
            if (goodSince == 0L) goodSince = now
            lostSince = 0L
        } else {
            if (lostSince == 0L) lostSince = now
            if (now - lostSince > 350) goodSince = 0L
        }
        if (setupVote >= 4 || raw == Setup.GOOD) setup = raw
        val dt = if (last == 0L) 0L else (now - last).coerceIn(0, 250)
        last = now
        val tracking = raw == Setup.GOOD && goodSince > 0 && now - goodSince >= 350
        if (!tracking || b == null) {
            if (goodSince == 0L) sides.forEach {
                it.f.reset()
                it.low = false
                it.armed = false
                it.max = 0.0
                it.cues.clear()
            }
            if (goodSince == 0L) badSince.clear()
            return View(setup, reps, holdMs, 0.0, null, null, false, false, quality, false)
        }
        return if (ho != null) hold(b, now, dt) else rep(b, now)
    }

    private fun rules(b: Body, rules: List<Rule>, depth: Double, now: Long, into: MutableSet<Cue>?): Cue? {
        var out: Cue? = null
        for (r in rules) {
            val view = when (r.need) {
                Need.SIDE -> b.facing < .5 || b.lean > 40
                Need.FRONT -> b.facing > .55
                Need.ANY -> true
            }
            if (view && depth >= r.from && r.bad(b)) {
                val s = badSince.getOrPut(r.cue) { now }
                if (now - s >= 320) {
                    into?.add(r.cue)
                    if (out == null) out = r.cue
                }
            } else badSince.remove(r.cue)
        }
        return out
    }

    /** Says a cue once, then leaves time to fix it. */
    private fun say(c: Cue?, now: Long): Cue? {
        if (c == null || now - anyAt < 4000 || now - (saidAt[c] ?: -99_999L) < 9000) return null
        anyAt = now
        saidAt[c] = now
        lastCue = c
        lastCueAt = now
        return c
    }

    private fun rep(b: Body, now: Long): View {
        val t = tr!!
        if (!t.place(b)) {
            if (awaySince == 0L) awaySince = now
            if (now - awaySince > 400) sides.forEach {
                it.armed = false
                it.low = false
                it.max = 0.0
                it.cues.clear()
            }
            return View(Setup.GOOD, reps, 0, 0.0, null, null, false, false, quality, true)
        }
        awaySince = 0L
        var newRep = false
        var partial = false
        var cue: Cue? = null
        var fixed: Cue? = null
        var depth = 0.0
        for ((i, s) in sides.withIndex()) {
            val q = (s.f.add(t.signal(b, i == 0), now) - t.start) / (t.end - t.start)
            depth = maxOf(depth, q)
            cue = cue ?: rules(b, t.rules, q, now, s.cues)
            if (!s.armed) {
                if (q < .22) {
                    s.armed = true
                    s.max = 0.0
                    s.since = now
                    s.cues.clear()
                }
                continue
            } // must first be seen at the start position
            if (q < .16 && s.max < .2) {
                s.since = now
                s.cues.clear()
            }
            s.max = maxOf(s.max, q)
            if (!s.low && q >= .92) {
                s.low = true
                s.lowAt = now
            }
            if (q < .24 && s.max > .3) {
                val took = now - s.since
                if (s.low && took >= t.minMs) {
                    reps++
                    newRep = true
                    val fast = t.minMs >= 700 && took < t.minMs * 1.7
                    if (fast) cue = cue ?: Cue.SLOWER
                    scores += (
                        100 - s.cues.size * 18 - (if (fast) 12 else 0) - (
                            (1.06 - s.max).coerceIn(
                                0.0,
                                .14
                            ) * 60
                            ).roundToInt()
                        ).coerceIn(20, 100)
                    judged++
                    val lc = lastCue
                    if (lc != null && lc !in s.cues && now - lastCueAt < 12_000 && lc != Cue.SLOWER) {
                        fixed = lc
                        lastCue = null
                    }
                } else if (!s.low && s.max in .5..(.92) && took >= t.minMs * .8) {
                    partial = true
                    cue = cue ?: t.partial
                }
                s.low = false
                s.max = 0.0
                s.since = now
                s.cues.clear()
            }
        }
        return View(Setup.GOOD, reps, 0, depth.coerceIn(0.0, 1.2), say(cue, now), fixed, partial, newRep, quality, true)
    }

    private fun hold(b: Body, now: Long, dt: Long): View {
        val h = ho!!
        holdSmooth.add(b.sag, now)
        val c = rules(b, h.rules, 1.0, now, null)
        val inside = h.inside(b)
        if (inside) {
            holdMs += dt
            judged++
            if (c != null) badFrames++
        }
        return View(Setup.GOOD, 0, holdMs, if (inside) 1.0 else 0.0, say(c, now), null, false, false, quality, true)
    }
}
