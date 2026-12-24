package com.kopanathi.fitx.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/** One tracked point. x and y are in the picture (0..1, y down), wx/wy/wz are metres around the hips. */
class Pt(val x: Float, val y: Float, val seen: Float, val wx: Float = 0f, val wy: Float = 0f, val wz: Float = 0f)

/** The 33 body points of one camera picture. `aspect` is width divided by height. */
class Body(val p: List<Pt>, val timeMs: Long, val aspect: Float) {
    companion object {
        const val NOSE = 0
        const val L_EAR = 7
        const val R_EAR = 8
        const val L_SHOULDER = 11
        const val R_SHOULDER = 12
        const val L_ELBOW = 13
        const val R_ELBOW = 14
        const val L_WRIST = 15
        const val R_WRIST = 16
        const val L_HIP = 23
        const val R_HIP = 24
        const val L_KNEE = 25
        const val R_KNEE = 26
        const val L_ANKLE = 27
        const val R_ANKLE = 28
        const val L_FOOT = 31
        const val R_FOOT = 32
    }

    fun ok(i: Int, min: Float = .55f) = p[i].let { it.seen >= min && it.x in -.03f..1.03f && it.y in -.03f..1.03f }

    fun ok(vararg i: Int) = i.all { ok(it) }

    private fun px(i: Int) = p[i].x * aspect

    private fun py(i: Int) = p[i].y

    fun dist(a: Int, b: Int) = hypot((px(a) - px(b)).toDouble(), (py(a) - py(b)).toDouble())

    /** Angle at b in the picture. */
    fun flat(a: Int, b: Int, c: Int): Double {
        val ux = px(a) - px(b)
        val uy = py(a) - py(b)
        val vx = px(c) - px(b)
        val vy = py(c) - py(b)
        val n = hypot(ux.toDouble(), uy.toDouble()) * hypot(vx.toDouble(), vy.toDouble())
        return if (n < 1e-6) 180.0 else deg(acos(((ux * vx + uy * vy) / n).coerceIn(-1.0, 1.0)))
    }

    /** Angle at b in space. */
    fun deep(a: Int, b: Int, c: Int): Double {
        val A = p[a]
        val B = p[b]
        val C = p[c]
        val ux = (A.wx - B.wx).toDouble()
        val uy = (A.wy - B.wy).toDouble()
        val uz = (A.wz - B.wz).toDouble()
        val vx = (C.wx - B.wx).toDouble()
        val vy = (C.wy - B.wy).toDouble()
        val vz = (C.wz - B.wz).toDouble()
        val n = sqrt(ux * ux + uy * uy + uz * uz) * sqrt(vx * vx + vy * vy + vz * vz)
        return if (n < 1e-9) flat(a, b, c) else deg(acos(((ux * vx + uy * vy + uz * vz) / n).coerceIn(-1.0, 1.0)))
    }

    private fun deg(r: Double) = r * 180 / PI

    /** 1 = facing the camera, 0 = side on. */
    val facing: Double get() {
        val t = (dist(L_SHOULDER, L_HIP) + dist(R_SHOULDER, R_HIP)) / 2
        return if (t < 1e-6) 0.0 else abs(px(L_SHOULDER) - px(R_SHOULDER)) / t
    }
    val left: Boolean get() = listOf(L_SHOULDER, L_ELBOW, L_WRIST, L_HIP, L_KNEE, L_ANKLE).sumOf {
        p[it].seen.toDouble()
    } >= listOf(R_SHOULDER, R_ELBOW, R_WRIST, R_HIP, R_KNEE, R_ANKLE).sumOf { p[it].seen.toDouble() }

    /** An angle that trusts the picture when side on and the 3D estimate when facing the camera. */
    fun angle(l: IntArray, r: IntArray): Double {
        val f = ((facing - .30) / .35).coerceIn(0.0, 1.0)

        fun one(s: IntArray) = flat(s[0], s[1], s[2]) * (1 - f) + deep(s[0], s[1], s[2]) * f
        val okL = s(l)
        val okR = s(r)
        return if (f > .6 && okL && okR) (one(l) + one(r)) / 2 else if (left && okL || !okR) one(l) else one(r)
    }

    fun side(l: IntArray, r: IntArray) = if (left) flat(l[0], l[1], l[2]) else flat(r[0], r[1], r[2])

    private fun s(i: IntArray) = i.all { ok(it) }

    val knee get() = angle(KL, KR)
    val elbow get() = angle(EL, ER)
    val hip get() = angle(HL, HR)
    val kneeL get() = one(KL)
    val kneeR get() = one(KR)
    val elbowL get() = one(EL)
    val elbowR get() = one(ER)
    val hipL get() = one(HL)
    val hipR get() = one(HR)
    val raiseL get() = flat(L_ELBOW, L_SHOULDER, L_HIP)
    val raiseR get() = flat(R_ELBOW, R_SHOULDER, R_HIP)

    private fun one(s: IntArray): Double {
        val f = ((facing - .30) / .35).coerceIn(0.0, 1.0)
        return flat(s[0], s[1], s[2]) * (1 - f) + deep(s[0], s[1], s[2]) * f
    }

    /** Torso angle from upright, 0 = standing tall, 90 = lying. */
    val lean: Double get() {
        val dx = (px(L_SHOULDER) + px(R_SHOULDER) - px(L_HIP) - px(R_HIP)) / 2
        val dy = (py(L_HIP) + py(R_HIP) - py(L_SHOULDER) - py(R_SHOULDER)) / 2
        return abs(deg(atan2(dx.toDouble(), dy.toDouble())))
    }

    /** How far the hips sit below (+) or above (-) the shoulder-to-ankle line, as a part of the body length. */
    val sag: Double get() {
        val s = if (left) L_SHOULDER else R_SHOULDER
        val h = if (left) L_HIP else R_HIP
        val onKnees = (if (left) flat(L_HIP, L_KNEE, L_ANKLE) else flat(R_HIP, R_KNEE, R_ANKLE)) < 145
        val k = if (left) (
            if (ok(
                    L_ANKLE
                ) &&
                !onKnees
            ) L_ANKLE else L_KNEE
            ) else (if (ok(R_ANKLE) && !onKnees) R_ANKLE else R_KNEE)
        val dx = px(k) - px(s)
        val dy = py(k) - py(s)
        val n = hypot(dx.toDouble(), dy.toDouble())
        if (n < 1e-6 || abs(dx) < 1e-4) return 0.0
        val t = (px(h) - px(s)) / dx
        return (py(h) - (py(s) + dy * t)) / n
    }

    private fun middle(a: Int, b: Int) = (py(a) + py(b)) / 2

    /** Hips close to the height of the feet: lying, sitting on the floor or in a plank, but not standing. */
    val low: Boolean get() = abs(
        middle(L_HIP, R_HIP) - middle(L_ANKLE, R_ANKLE)
    ) < 1.2 * maxOf(dist(L_SHOULDER, L_HIP), dist(R_SHOULDER, R_HIP))

    /** The bend of the elbow in a curl. From the front it is read from how high the hand is, because the picture hides the bend itself. */
    val curl: Double get() {
        val f = ((facing - .30) / .35).coerceIn(0.0, 1.0)

        fun front(s: Int, e: Int, w: Int): Double {
            val up = (py(e) - py(s)).toDouble().coerceAtLeast(1e-3)
            return 90 - deg(kotlin.math.asin(((py(e) - py(w)) / up * 1.05).coerceIn(-1.0, 1.0)))
        }
        val near = if (left) flat(L_SHOULDER, L_ELBOW, L_WRIST) else flat(R_SHOULDER, R_ELBOW, R_WRIST)
        return near * (1 - f) + (front(L_SHOULDER, L_ELBOW, L_WRIST) + front(R_SHOULDER, R_ELBOW, R_WRIST)) / 2 * f
    }
    val kneeGap: Double get() = dist(L_KNEE, R_KNEE) / maxOf(dist(L_ANKLE, R_ANKLE), 1e-6)

    /** Horizontal shift of the elbow from the shoulder-hip line, in torso lengths. */
    val elbowDrift: Double get() {
        val s = if (left) L_SHOULDER else R_SHOULDER
        val e = if (left) L_ELBOW else R_ELBOW
        val h = if (left) L_HIP else R_HIP
        return abs(px(e) - px(s)) / maxOf(dist(s, h), 1e-6)
    }
    private val KL = intArrayOf(L_HIP, L_KNEE, L_ANKLE)
    private val KR = intArrayOf(R_HIP, R_KNEE, R_ANKLE)
    private val EL = intArrayOf(L_SHOULDER, L_ELBOW, L_WRIST)
    private val ER = intArrayOf(R_SHOULDER, R_ELBOW, R_WRIST)
    private val HL = intArrayOf(L_SHOULDER, L_HIP, L_KNEE)
    private val HR = intArrayOf(R_SHOULDER, R_HIP, R_KNEE)
}

enum class Need { SIDE, FRONT, ANY }

enum class Cue(val region: String) {
    DEEPER("knees"),
    KNEES_OUT("knees"),
    CHEST_UP("back"),
    HIPS_UP("hips"),
    HIPS_DOWN("hips"),
    LOWER_CHEST("elbows"),
    ELBOWS_IN("elbows"),
    STAND_TALL("back"),
    EVEN_ARMS("elbows"),
    NOT_SO_HIGH("shoulders"),
    HIGHER("shoulders"),
    HIPS_BACK("hips"),
    KEEP_BACK_STILL("back"),
    PRESS_FULL("elbows"),
    CURL_FULL("elbows"),
    LIFT_HIPS("hips"),
    KNEES_HIGH("knees"),
    SLOWER("hips"),
    PULL_BACK("elbows"),
    RANGE("hips")
}

/** Something wrong with the picture, not with the person. */
enum class Setup { NOBODY, STEP_BACK, COME_CLOSER, SHOW_LEGS, SHOW_ARMS, TURN_SIDE, FACE_ME, CENTRE, GOOD }

class Rule(val cue: Cue, val from: Double, val need: Need = Need.ANY, val bad: (Body) -> Boolean)

/**
 * How the camera follows one exercise.
 * signal: the angle that shows the movement. start and end are its values at the top and at full range.
 * place: the position the body has to be in, so that marching is never taken for a bridge or a plank.
 */
class Tracker(
    val need: Need,
    val points: IntArray,
    val start: Double,
    val end: Double,
    val partial: Cue,
    val minMs: Long = 700,
    val eachSide: Boolean = false,
    val rules: List<Rule> = emptyList(),
    val place: (Body) -> Boolean = { true },
    val signal: (Body, Boolean) -> Double
)

class Hold(val need: Need, val points: IntArray, val rules: List<Rule>, val inside: (Body) -> Boolean)

object Trackers {
    private val LEGS = intArrayOf(Body.L_HIP, Body.R_HIP, Body.L_KNEE, Body.R_KNEE, Body.L_ANKLE, Body.R_ANKLE)
    private val BODY = intArrayOf(Body.L_SHOULDER, Body.R_SHOULDER)
    private val ARMS =
        intArrayOf(
            Body.L_SHOULDER,
            Body.R_SHOULDER,
            Body.L_ELBOW,
            Body.R_ELBOW,
            Body.L_WRIST,
            Body.R_WRIST,
            Body.L_HIP,
            Body.R_HIP
        )
    private val RAISE = intArrayOf(Body.L_SHOULDER, Body.R_SHOULDER, Body.L_ELBOW, Body.R_ELBOW, Body.L_HIP, Body.R_HIP) // hands may be hidden by dumbbells

    // side-on moves only need the side that faces the camera; see Watcher.visible()
    private val knees = Rule(Cue.KNEES_OUT, .45, Need.FRONT) { it.kneeGap < .78 }
    private val chest = Rule(Cue.CHEST_UP, .45, Need.SIDE) { it.lean > 58 }
    private val sagging = Rule(Cue.HIPS_UP, .0) { it.sag > .075 }
    private val piking = Rule(Cue.HIPS_DOWN, .0) { it.sag < -.115 }

    private fun squat(end: Double, need: Need = Need.ANY) =
        Tracker(need, LEGS + BODY, 168.0, end, Cue.DEEPER, 900, rules = listOf(knees, chest)) { b, _ -> b.knee }

    private val upright: (Body) -> Boolean = { it.lean < 40 }
    private val flatOut: (Body) -> Boolean = { it.lean > 45 }

    private fun push(end: Double) =
        Tracker(Need.SIDE, ARMS, 150.0, end, Cue.LOWER_CHEST, 800, rules = listOf(sagging, piking), place = flatOut) {
                b,
                _
            ->
            b.elbow
        }

    val reps: Map<String, Tracker> = mapOf(
        "squat" to squat(102.0), "goblet_squat" to squat(102.0), "sumo_squat" to squat(108.0, Need.FRONT),
        "reverse_lunge" to Tracker(
            Need.SIDE,
            LEGS + BODY,
            160.0,
            96.0,
            Cue.DEEPER,
            900,
            rules = listOf(
                Rule(Cue.CHEST_UP, .4) {
                    it.lean > 30
                }
            )
        ) { b, _ -> minOf(b.kneeL, b.kneeR) },
        "split_squat" to Tracker(
            Need.SIDE,
            LEGS + BODY,
            124.0,
            96.0,
            Cue.DEEPER,
            900,
            rules = listOf(
                Rule(Cue.CHEST_UP, .4) {
                    it.lean > 30
                }
            )
        ) { b, _ -> minOf(b.kneeL, b.kneeR) },
        "side_lunge" to Tracker(Need.FRONT, LEGS + BODY, 166.0, 118.0, Cue.DEEPER, 900) { b, _ ->
            minOf(b.kneeL, b.kneeR)
        },
        "hip_hinge" to Tracker(
            Need.SIDE,
            LEGS + BODY,
            166.0,
            112.0,
            Cue.HIPS_BACK,
            1000,
            rules = listOf(
                Rule(Cue.HIPS_BACK, .5) {
                    it.knee < 122
                }
            )
        ) { b, _ -> b.hip },
        "romanian_deadlift" to Tracker(
            Need.SIDE,
            LEGS + BODY,
            166.0,
            114.0,
            Cue.HIPS_BACK,
            1000,
            rules = listOf(
                Rule(Cue.HIPS_BACK, .5) {
                    it.knee < 120
                }
            )
        ) { b, _ -> b.hip },
        "glute_bridge" to Tracker(Need.SIDE, LEGS + BODY, 132.0, 163.0, Cue.LIFT_HIPS, 900, place = {
            it.low && it.lean > 45
        }) { b, _ -> b.hip },
        "pushup" to push(
            90.0
        ),
        "knee_pushup" to push(92.0), "incline_pushup" to push(92.0), "close_pushup" to push(90.0),
        "pike_pushup" to Tracker(Need.SIDE, ARMS, 152.0, 118.0, Cue.LOWER_CHEST, 800, place = flatOut) { b, _ ->
            b.elbow
        },
        "shoulder_press" to Tracker(
            Need.FRONT,
            ARMS,
            78.0,
            148.0,
            Cue.PRESS_FULL,
            800,
            rules = listOf(
                Rule(Cue.EVEN_ARMS, .35) {
                    abs(it.elbowL - it.elbowR) > 32
                },
                Rule(Cue.STAND_TALL, .3, Need.SIDE) {
                    it.lean > 16
                }
            ),
            place = upright
        ) { b, _ ->
            if ((b.p[Body.L_WRIST].y + b.p[Body.R_WRIST].y) <
                (b.p[Body.L_ELBOW].y + b.p[Body.R_ELBOW].y)
            ) b.elbow else 60.0
        },
        "lateral_raise" to Tracker(
            Need.FRONT,
            RAISE,
            24.0,
            74.0,
            Cue.HIGHER,
            900,
            rules = listOf(
                Rule(Cue.NOT_SO_HIGH, .9) {
                    maxOf(it.raiseL, it.raiseR) > 112
                },
                Rule(Cue.EVEN_ARMS, .4) {
                    abs(it.raiseL - it.raiseR) > 26
                }
            ),
            place = upright
        ) { b, _ -> (b.raiseL + b.raiseR) / 2 },
        "curl" to curl(), "hammer_curl" to curl(),
        "row" to Tracker(
            Need.SIDE,
            ARMS,
            152.0,
            98.0,
            Cue.PULL_BACK,
            800,
            rules = listOf(
                Rule(Cue.KEEP_BACK_STILL, .3) {
                    it.lean < 24
                }
            )
        ) { b, _ -> b.elbow },
        "triceps_extension" to Tracker(Need.SIDE, ARMS, 150.0, 86.0, Cue.RANGE, 900) { b, _ -> b.elbow },
        "crunch" to Tracker(Need.SIDE, LEGS + BODY, 127.0, 100.0, Cue.RANGE, 800, place = {
            it.low && it.lean > 25
        }) { b, _ -> b.hip },
        "jumping_jack" to Tracker(
            Need.FRONT,
            RAISE + intArrayOf(Body.L_ANKLE, Body.R_ANKLE),
            38.0,
            122.0,
            Cue.HIGHER,
            450,
            place = upright
        ) {
                b,
                _
            ->
            (b.raiseL + b.raiseR) / 2
        },
        "high_knees" to Tracker(
            Need.ANY,
            LEGS + BODY,
            158.0,
            116.0,
            Cue.KNEES_HIGH,
            220,
            eachSide = true,
            place = upright
        ) {
                b,
                l
            ->
            if (l) b.hipL else b.hipR
        },
        "mountain_climber" to Tracker(
            Need.SIDE, LEGS + BODY, 142.0, 84.0, Cue.KNEES_HIGH, 260, eachSide = true,
            rules = listOf(
                piking
            ),
            place = {
                it.low && it.lean > 50
            }
        ) { b, l -> if (l) b.hipL else b.hipR }
    )

    private fun curl() = Tracker(
        Need.ANY,
        ARMS,
        146.0,
        78.0,
        Cue.CURL_FULL,
        900,
        rules = listOf(
            Rule(Cue.ELBOWS_IN, .4, Need.SIDE) {
                it.elbowDrift > .38
            },
            Rule(Cue.STAND_TALL, .2, Need.SIDE) {
                it.lean > 17
            }
        ),
        place = { upright(it) && (it.left || it.raiseR < 55) && (!it.left || it.raiseL < 55) }
    ) { b, _ -> b.curl }

    val holds: Map<String, Hold> = mapOf(
        "plank" to Hold(
            Need.SIDE,
            ARMS + LEGS,
            listOf(
                Rule(Cue.HIPS_UP, .0) {
                    it.sag > .07
                },
                Rule(Cue.HIPS_DOWN, .0) { it.sag < -.11 }
            )
        ) { it.lean > 58 && it.low && it.sag < .16 && it.sag > -.22 },
        "wall_sit" to Hold(
            Need.SIDE,
            LEGS + BODY,
            listOf(
                Rule(Cue.DEEPER, .0) {
                    it.knee > 112
                }
            )
        ) { it.knee in 68.0..128.0 && maxOf(it.kneeL, it.kneeR) < 136 && it.lean < 24 }
    )

    fun supported(id: String) = id in reps || id in holds
}
