package com.kopanathi.fitx.core

import com.kopanathi.fitx.core.Pattern.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Item(
    val id: String,
    val sets: Int,
    val target: Int,
    val rest: Int,
    val weightKg: Double = 0.0,
    val note: String = ""
) {
    val ex get() = Catalog.need(id)

    /** Rough time for the whole item, in seconds. */
    val seconds get() = sets * ((if (ex.timed) target.toDouble() else target * ex.repSeconds) + 8 + rest).roundToInt()

    fun toMap(): Map<String, Any?> =
        mapOf("id" to id, "sets" to sets, "target" to target, "rest" to rest, "weightKg" to weightKg, "note" to note)

    companion object {
        fun of(m: Map<String, Any?>) = Item(
            m.str("id") ?: "squat",
            m.int("sets") ?: 3,
            m.int("target") ?: 8,
            m.int("rest") ?: 45,
            m.dbl("weightKg") ?: 0.0,
            m.str("note") ?: ""
        )
    }
}

data class Workout(
    val date: String,
    val title: String,
    val warm: List<Item>,
    val main: List<Item>,
    val cool: List<Item>,
    val why: List<String>,
    val assigned: Boolean = true
) {
    val sets get() = main.sumOf { it.sets }
    val minutes get() = max(1, ((warm + main + cool).sumOf { it.seconds } / 60.0).roundToInt())
    val muscles get() = main.flatMap { it.ex.primary }.distinct()

    fun toMap(): Map<String, Any?> = mapOf(
        "date" to date,
        "title" to title,
        "warm" to warm.map {
            it.toMap()
        },
        "main" to main.map { it.toMap() },
        "cool" to cool.map { it.toMap() },
        "why" to why,
        "assigned" to assigned
    )

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun of(m: Map<String, Any?>): Workout {
            fun l(k: String) = m.list(k).map { Item.of(it as Map<String, Any?>) }.filter { Catalog[it.id] != null }
            return Workout(
                m.str("date") ?: "",
                m.str("title") ?: "",
                l("warm"),
                l("main"),
                l("cool"),
                m.list("why").filterIsInstance<String>(),
                m["assigned"] != false
            )
        }
    }
}

/** What the person tells the coach today. It changes today's workout, never the streak rules. */
data class Today(
    val energy: Energy = Energy.NORMAL,
    val minutes: Int? = null,
    val noGear: Boolean = false,
    val quiet: Boolean = false,
    val sore: Set<Area> = emptySet(),
    val swaps: Map<String, String> = emptyMap(),
    val extra: Boolean = false
)

enum class Energy(val label: String) { LOW("Tired"), NORMAL("Okay"), HIGH("Fresh") }

enum class Split(val title: String, val order: List<Pattern>) {
    FULL_A("Full body: strength", listOf(SQUAT, PUSH, PULL, HINGE, CORE_STABLE, PRESS, CALF, CORE_ROTATE)),
    FULL_B("Full body: balance", listOf(LUNGE, PRESS, BACK_EXT, BRIDGE, CORE_FRONT, PUSH, BICEPS, CORE_ROTATE)),
    FULL_C("Full body: power", listOf(HINGE, PUSH, SQUAT, PULL, CORE_ROTATE, TRICEPS, LATERAL, CORE_STABLE)),
    UPPER("Upper body", listOf(PUSH, PULL, PRESS, BACK_EXT, BICEPS, TRICEPS, LATERAL, CORE_STABLE)),
    LOWER("Lower body and core", listOf(SQUAT, HINGE, LUNGE, BRIDGE, CORE_FRONT, CALF, CORE_ROTATE, CORE_STABLE)),
    PUSH_DAY("Push: chest, shoulders, triceps", listOf(PUSH, PRESS, TRICEPS, LATERAL, CORE_STABLE, PUSH, CORE_FRONT)),
    PULL_DAY("Pull: back and biceps", listOf(PULL, BACK_EXT, BICEPS, BRIDGE, CORE_ROTATE, CORE_STABLE, HINGE)),
    LEG_DAY("Legs and glutes", listOf(SQUAT, LUNGE, HINGE, BRIDGE, CALF, CORE_FRONT, SQUAT)),
    ENGINE("Cardio and core", listOf(CARDIO, SQUAT, CORE_STABLE, CARDIO, CORE_ROTATE, LUNGE, CORE_FRONT)),
    RECOVER("Easy recovery", listOf(BRIDGE, CORE_STABLE, BACK_EXT, CORE_FRONT))
}

object Planner {
    /** At most six training days: one full rest day a week is part of the plan. */
    fun trainingDays(p: Profile): Set<DayOfWeek> {
        val d = p.days.ifEmpty { setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY) }
        return if (d.size == 7) d - DayOfWeek.SUNDAY else d
    }

    fun isTraining(p: Profile, d: LocalDate) = d.dayOfWeek in trainingDays(p)

    fun next(p: Profile, from: LocalDate): LocalDate =
        generateSequence(from) { it.plusDays(1) }.first { isTraining(p, it) }

    fun splits(p: Profile): List<Split> {
        val n = trainingDays(p).size
        val sweat = Goal.LOSE_FAT in p.goals || Goal.STAMINA in p.goals
        return when {
            n <= 2 -> listOf(Split.FULL_A, Split.FULL_B)
            n == 3 -> listOf(Split.FULL_A, Split.FULL_B, if (sweat) Split.ENGINE else Split.FULL_C)
            n == 4 -> if (sweat) listOf(
                Split.UPPER,
                Split.LOWER,
                Split.ENGINE,
                Split.FULL_A
            ) else listOf(Split.UPPER, Split.LOWER, Split.UPPER, Split.LOWER)
            n == 5 -> listOf(
                Split.PUSH_DAY,
                Split.LEG_DAY,
                Split.PULL_DAY,
                if (sweat) Split.ENGINE else Split.LOWER,
                Split.UPPER
            )
            else -> listOf(
                Split.PUSH_DAY,
                Split.PULL_DAY,
                Split.LEG_DAY,
                if (sweat) Split.ENGINE else Split.UPPER,
                Split.LOWER,
                Split.RECOVER
            )
        }
    }

    fun splitFor(p: Profile, d: LocalDate): Split {
        val days = trainingDays(p).sortedBy { it.value }
        val i = max(0, days.indexOf(d.dayOfWeek))
        val s = splits(p)
        return s[i % s.size]
    }

    // ------------------------------------------------------------ learning from what really happened

    /** Where a person is with one exercise, worked out from their own finished sets. */
    data class Progress(
        val target: Int,
        val sets: Int,
        val weightKg: Double,
        val note: String,
        val step: Int,
        val times: Int
    )

    fun levelCap(p: Profile, history: List<Session>): Int {
        val done = history.count { it.complete }
        val base = when (p.level) {
            Level.BEGINNER -> 1
            Level.INTERMEDIATE -> 2
            Level.ADVANCED -> 3
        }
        return min(
            3,
            base +
                if (p.level == Level.BEGINNER &&
                    done >= 6
                ) 1 else if (p.level == Level.INTERMEDIATE && done >= 18) 1 else 0
        )
    }

    fun progress(e: Exercise, p: Profile, history: List<Session>): Progress {
        val lo = e.range.first
        val hi = e.range.last
        val start = when (p.level) {
            Level.BEGINNER -> lo
            Level.INTERMEDIATE -> lo + (hi - lo) / 3
            Level.ADVANCED -> lo + (hi - lo) / 2
        }
        val baseSets = if (p.level == Level.BEGINNER) 2 else 3
        val stepSize = if (e.timed) 5 else if (hi - lo > 20) 4 else if (hi - lo > 10) 2 else 1
        var target = start
        var sets = baseSets
        var kg = 0.0
        var note = ""
        var times = 0
        var step = 0
        for (s in history.filter { h -> h.sets.any { it.exercise == e.id } }.sortedBy { it.finishedAt }) {
            val l = s.sets.filter { it.exercise == e.id }
            val aim = l.maxOf { it.target }
            val hit = l.sumOf { min(it.done, it.target) } / max(1.0, l.sumOf { it.target }.toDouble())
            times++
            if (l.any { it.weightKg > 0 }) kg = l.maxOf { it.weightKg }
            val q = l.mapNotNull { it.quality }.takeIf { it.isNotEmpty() }?.average()
            when {
                e.id in s.pain -> {
                    target = max(lo, (aim * .7).roundToInt())
                    sets = max(1, sets - 1)
                    note = "Lighter, because this hurt last time."
                    step = -2
                }
                s.effort == Effort.TOO_HARD || hit < .7 -> {
                    target = max(lo, aim - stepSize * 2)
                    note = "A little less than last time, so every rep can be a good one."
                    step = -1
                }
                q != null && q < 60 -> {
                    target = aim
                    note = "Same number as last time. Let's make the movement cleaner first."
                    step = 0
                }
                hit >= .99 && s.effort != Effort.HARD -> {
                    val up = if (s.effort == Effort.EASY) stepSize * 2 else stepSize
                    if (aim + up <= hi) {
                        target = aim + up
                        note = "You finished every rep last time, so there are $up more per set."
                        if (e.timed) note = "You held the full time, so it is $up seconds longer."
                        step = 1
                    } else if (e.loaded) {
                        target = lo
                        note = "You reached $hi reps. Pick a slightly heavier dumbbell today."
                        step = 2
                    } else if (sets < 4) {
                        target = aim
                        sets++
                        note = "You reached the top of the range, so there is one more set."
                        step = 2
                    } else {
                        target = hi
                        note = "You have mastered this one."
                        step = 3
                    }
                }
                else -> {
                    target = aim
                    note = "Same as last time. Aim to finish every set."
                    step = 0
                }
            }
        }
        return Progress(target.coerceIn(lo, hi), sets.coerceIn(1, 4), kg, note, step, times)
    }

    private fun mix(vararg x: Any): Int {
        var h = 17
        for (a in x) h = h * 31 + a.hashCode()
        h = h xor (h ushr 15)
        h *= -2048144789
        h = h xor (h ushr 13)
        return h and 0x7fffffff
    }

    // ------------------------------------------------------------ today's workout
    fun workout(p: Profile, date: LocalDate, history: List<Session>, t: Today = Today()): Workout {
        val past = history.filter {
            it.date < date.toString() || (t.extra && it.date <= date.toString())
        }.sortedBy { it.date }
        val why = ArrayList<String>()
        val training = isTraining(p, date)
        val base = if (training || t.extra) splitFor(p, if (training) date else next(p, date)) else Split.RECOVER
        val split = if (t.energy == Energy.LOW && base == Split.ENGINE) Split.RECOVER else base
        val minutes = t.minutes ?: p.minutes
        val quiet = p.quiet || t.quiet
        val cap = levelCap(p, past)
        val recent = past.lastOrNull { it.complete && ChronoUnit.DAYS.between(day(it.date), date) <= 1 }
        val tired = recent?.sets?.flatMap { Catalog[it.exercise]?.primary ?: emptyList() }?.toSet() ?: emptySet()
        val sore = t.sore.flatMap { it.muscles }.toSet()
        val hurt = past.filter { ChronoUnit.DAYS.between(day(it.date), date) <= 14 }.flatMap { it.pain }.toSet()
        val focus = p.focus.flatMap { it.muscles }.toSet()

        // how long the parts may take
        val warmTime = if (minutes <= 12) 60 else if (minutes <= 25) 120 else 180
        val coolTime = if (minutes <= 12) 40 else if (minutes <= 25) 90 else 150
        val budget = max(200, minutes * 60 - warmTime - coolTime)
        val volume = when (t.energy) {
            Energy.LOW -> .7
            Energy.NORMAL -> 1.0
            Energy.HIGH -> 1.0
        }

        val chosen = ArrayList<Item>()
        var used = 0
        val skippedForLimit = LinkedHashSet<String>()
        val order = ArrayList(split.order)
        val seen = HashSet<String>()
        if ((Goal.LOSE_FAT in p.goals || Goal.STAMINA in p.goals) &&
            split != Split.RECOVER &&
            CARDIO !in order &&
            minutes >= 20
        ) order.add(
            min(3, order.size),
            CARDIO
        )
        if (focus.isNotEmpty()) order.sortBy { pat ->
            val i = split.order.indexOf(pat).let { if (it < 0) 3 else it }
            val hit = Catalog.all.any { it.pattern == pat && it.primary.any { m -> m in focus } }
            i - if (hit) 2 else 0
        }
        // the first two moves lead the session; the order after them is personal and changes every week
        if (order.size > 3) {
            val tail = order.drop(2).sortedBy {
                split.order.indexOf(
                    it
                ).coerceAtLeast(
                    0
                ) + mix(p.seed, date.toEpochDay() / 7, it.name) % 100 / 25.0 - if (Catalog.all.any { e ->
                        e.pattern == it && e.primary.any { m -> m in focus }
                    }
                ) 2.0 else .0
            }
            for (i in tail.indices) order[i + 2] = tail[i]
        }

        fun candidates(pat: Pattern) = Catalog.all.filter { e ->
            e.pattern == pat &&
                e.id !in seen &&
                Catalog.usable(
                    e,
                    p,
                    t.noGear,
                    quiet
                ) &&
                e.level <= cap &&
                e.id !in hurt &&
                e.primary.none {
                    it in sore
                }
        }

        fun score(e: Exercise): Double {
            val last = past.lastOrNull { s -> s.sets.any { it.exercise == e.id } }
            val days = last?.let { ChronoUnit.DAYS.between(day(it.date), date).toInt() } ?: 9
            return e.level * 1.6 + (
                if (e.primary.any {
                        it in focus
                    }
                ) 2.5 else .0
                ) + (if (e.loaded && Goal.BUILD_MUSCLE in p.goals) 1.5 else .0) + (
                if (e.primary.any {
                        it in tired
                    }
                ) -2.5 else .0
                ) + (if (days <= 2) -1.2 else .0) + mix(p.seed, date.toEpochDay() / 7, e.id) % 100 / 30.0
        }

        fun fit(e: Exercise): Item {
            val g = progress(e, p, past)
            var sets = g.sets
            if (Goal.GET_STRONGER in p.goals && e.loaded) sets = min(4, sets + 1)
            if (split == Split.RECOVER) sets = min(2, sets)
            if (minutes <= 12) sets = min(2, sets)
            if (t.energy == Energy.LOW) sets = max(1, (sets * volume).toInt())
            var target = g.target
            if (split == Split.RECOVER) target = max(e.range.first, (target * .8).roundToInt())
            if (e.switchHalf && target % 2 == 1) target++
            val rest = (
                e.rest * when {
                    minutes <= 12 -> .6
                    Goal.LOSE_FAT in p.goals || Goal.STAMINA in p.goals -> .8
                    Goal.GET_STRONGER in p.goals -> 1.3
                    else -> 1.0
                }
                ).roundToInt()
            return Item(e.id, sets, target, rest, g.weightKg, g.note)
        }
        for (round in 0..1) {
            for (pat in order) {
                if (chosen.size >= 8 || used >= budget * .92) break
                if (round == 1 && chosen.size >= 4 && used > budget * .75) break
                if (round == 1 && pat == CARDIO && chosen.count { it.ex.pattern == CARDIO } > 1) continue
                Catalog.all.filter {
                    it.pattern == pat && it.avoid.any { l -> l in p.limits }
                }.forEach { skippedForLimit += it.name }
                val e = candidates(pat).maxByOrNull { score(it) } ?: continue
                val it2 = fit(e)
                if (chosen.isNotEmpty() && used + it2.seconds > budget * 1.12) {
                    val one = it2.copy(sets = max(1, it2.sets - 1))
                    if (used + one.seconds > budget * 1.12) continue
                    chosen += one
                    used += one.seconds
                } else {
                    chosen += it2
                    used += it2.seconds
                }
                seen += e.id
            }
        }
        if (chosen.isEmpty()) for (id in listOf(
            "dead_bug",
            "glute_bridge",
            "bird_dog",
            "calf_raise"
        )) {
            Catalog[id]?.takeIf {
                Catalog.usable(it, p, t.noGear, quiet)
            }?.let { chosen += fit(it) }
        }
        val main = chosen.map { i -> t.swaps[i.id]?.let { Catalog[it] }?.let { fit(it) } ?: i }

        // warm-up prepares the joints used today; the cool-down stretches the muscles that worked
        val warm = ArrayList<Item>()
        var w = 0
        for (e in Catalog.all.filter { it.pattern == WARM }) {
            if (w < warmTime) {
                val s = min(e.range.last, max(e.range.first, warmTime / 3))
                warm += Item(e.id, 1, s, 0)
                w += s
            }
        }
        val worked = main.flatMap { it.ex.primary }.toSet()
        val cool = ArrayList<Item>()
        var c = 0
        for (e in Catalog.all.filter {
            it.pattern == STRETCH && Catalog.usable(it, p, t.noGear, quiet)
        }.sortedByDescending { e ->
            e.primary.count { it in worked } * 10 + mix(p.seed, date.toEpochDay(), e.id) % 5
        }) {
            if (c < coolTime) {
                cool += Item(e.id, 1, e.range.first, 0)
                c += e.range.first + 8
            }
        }

        // ------------------------------------------------ the reasons, in plain words
        if (t.extra) why += "This is an extra workout. It counts in your history, and your streak stays as it is."
        else if (!training) why +=
            "Today is a rest day, so this is only an easy session. Your streak is safe without it."
        if (split == Split.RECOVER &&
            training
        ) why +=
            if (base !=
                split
            ) "You said you are tired, so today is gentle movement instead of cardio." else "Muscles grow while they recover, so today is light on purpose."
        else if (tired.isNotEmpty() && recent != null) {
            val fresh = worked - tired
            val a = names(tired)
            val b = names(fresh)
            if (b.isNotEmpty() && a.isNotEmpty()) why += "You trained $a last time, so today puts more work on $b."
        }
        if (training && !t.extra && split != Split.RECOVER) {
            val n = next(p, date.plusDays(1))
            val s2 = splitFor(p, n)
            if (s2 != split) why += "Today is ${split.title.substringBefore(
                ":"
            ).lowercase()}. ${s2.title.substringBefore(
                ":"
            )} comes on ${n.dayOfWeek.name.lowercase().replaceFirstChar {
                it.uppercase()
            }}, so every part gets time to recover."
        }
        why += goalReason(p)
        val up = main.filter { progress(it.ex, p, past).step > 0 }
        if (up.isNotEmpty()) why += "You did well on ${up.take(2).joinToString(" and ") {
            it.ex.name.lowercase()
        }}, so ${if (up.size == 1) "it moves" else "they move"} up a step."
        val down = main.filter { progress(it.ex, p, past).step < 0 }
        if (down.isNotEmpty()) why += "I made ${down.first().ex.name.lowercase()} easier after your last session."
        if (hurt.isNotEmpty()) why += "I left out ${hurt.mapNotNull {
            Catalog[it]?.name?.lowercase()
        }.take(2).joinToString(" and ")} because you reported pain. If pain stays, please see a doctor."
        if (skippedForLimit.isNotEmpty() &&
            p.limits.isNotEmpty()
        ) why += "I kept away from moves that load your ${p.limits.joinToString(
            " and "
        ) {
            it.label.lowercase()
        }}, such as ${skippedForLimit.first().lowercase()}."
        if (t.sore.isNotEmpty()) why += "Your ${t.sore.joinToString(" and ") {
            it.label.lowercase()
        }} ${if (t.sore.size == 1 &&
            t.sore.first() !in setOf(
                Area.SHOULDERS,
                Area.ARMS,
                Area.GLUTES,
                Area.LEGS
            )
        ) "is" else "are"} sore, so ${if (t.sore.size == 1) "that area rests" else "those areas rest"} today."
        if (t.energy == Energy.LOW) why += "You are tired, so there are fewer sets. Showing up is what counts."
        if (t.minutes != null && t.minutes < p.minutes) why += "This is the ${t.minutes}-minute version for a busy day."
        if (t.noGear) why += "No equipment needed today."
        if (quiet) why += "There is no jumping, so your neighbours can relax."
        val total =
            Workout(
                date.toString(),
                if (t.minutes != null && t.minutes <= 12) "Quick ${split.title.substringBefore(
                    ":"
                ).lowercase()}" else split.title,
                warm,
                main,
                cool,
                why,
                !t.extra
            )
        return total
    }

    private fun names(m: Set<String>) = Area.values().filter { a ->
        a.muscles.any { it in m }
    }.map { it.label.lowercase() }.take(2).joinToString(" and ")

    private fun goalReason(p: Profile): String = when {
        Goal.BUILD_MUSCLE in p.goals || p.goal == Physique.MUSCULAR -> "To build towards your ${p.goal.label.lowercase()} goal, each set should end when only two or three good reps are left."
        Goal.LOSE_FAT in p.goals -> "Short rests keep your heart rate up, which supports your fat-loss goal while you keep your muscle."
        Goal.GET_STRONGER in p.goals -> "Longer rests help you give every set full strength."
        Goal.STAMINA in p.goals -> "Steady movement with short rests builds your stamina."
        Goal.FLEXIBILITY in p.goals -> "Move through the full range. That is what improves how you move."
        else -> "A mix of strength, balance and stamina keeps you fit for everyday life."
    }

    /** Other exercises for the same job, for "swap this". */
    fun swaps(id: String, p: Profile, t: Today = Today()): List<Exercise> {
        val e = Catalog.need(id)
        return Catalog.all.filter {
            it.id != id && it.pattern !in setOf(WARM, STRETCH) && Catalog.usable(it, p, t.noGear, p.quiet || t.quiet)
        }
            .map {
                it to (
                    it.primary.count { m ->
                        m in e.primary
                    } * 3 + it.secondary.count { m ->
                        m in e.primary
                    } + (if (it.pattern == e.pattern) 3 else 0) - abs(it.level - e.level)
                    )
            }.filter { it.second > 1 }.sortedByDescending { it.second }.map { it.first }.take(5)
    }

    fun week(p: Profile, monday: LocalDate, history: List<Session>): List<Pair<LocalDate, Split?>> = (0L..6L).map {
        monday.plusDays(it)
    }.map { it to if (isTraining(p, it)) splitFor(p, it) else null }
}

/** Honest targets: healthy weight range, safe weekly change, and a range of weeks instead of a promise. */
object Goals {
    const val MIN_BMI = 18.5
    const val MAX_BMI = 30.0

    fun healthyRange(heightCm: Int): ClosedFloatingPointRange<Double> {
        val h = heightCm / 100.0
        return r1(MIN_BMI * h * h)..r1(24.9 * h * h)
    }

    fun suggest(p: Profile): Double {
        val h = p.heightCm / 100.0
        val want = p.goal.bmi(p.sex) * h * h
        val bounded = want.coerceIn(p.weightKg * .80, p.weightKg * 1.15)
        return r1(max(bounded, MIN_BMI * h * h))
    }

    fun clampTarget(p: Profile, kg: Double): Double {
        val h = p.heightCm / 100.0
        return r1(kg.coerceIn(MIN_BMI * h * h, max(MAX_BMI * h * h, p.weightKg)))
    }

    data class Plan(val lowWeeks: Int, val highWeeks: Int, val weeklyKg: Double, val text: String)

    fun timeline(p: Profile): Plan {
        val diff = p.targetKg - p.weightKg
        val rate = if (diff < 0) min(.7, p.weightKg * .006) else .2
        val byWeight = if (abs(diff) < .5) 0.0 else abs(diff) / rate
        val gain = max(0.0, p.goal.muscle - p.now.muscle)
        val perWeek = when (p.level) {
            Level.BEGINNER -> .011
            Level.INTERMEDIATE -> .007
            Level.ADVANCED -> .004
        } * min(1.25, .55 + Planner.trainingDays(p).size * .15)
        val byMuscle = gain / perWeek
        val w = max(4.0, max(byWeight, byMuscle))
        val lo = ceil(w).toInt()
        val hi = ceil(w * 1.4).toInt()
        val r = r1(if (diff == 0.0) 0.0 else rate)
        return Plan(
            lo,
            hi,
            if (diff < 0) -r else r,
            when {
                abs(diff) < .5 -> "Keep your weight steady and build strength."
                diff < 0 -> "Up to $r kg a week is a safe pace for you."
                else -> "About $r kg a week keeps most of the gain as muscle."
            }
        )
    }

    /** 0 to 1: how far the measured weight and the finished workouts have come. */
    fun progress(p: Profile, history: List<Session>, weights: List<Weigh>): Double {
        val need = timeline(p).lowWeeks * Planner.trainingDays(p).size
        val work = min(1.0, history.count { it.complete && it.assigned } / max(1.0, need.toDouble()))
        val start = if (p.startKg > 0) p.startKg else p.weightKg
        val span = p.targetKg - start
        if (abs(span) < .5) return work
        val now = weights.maxByOrNull { it.date }?.kg ?: p.weightKg
        val kg = ((now - start) / span).coerceIn(0.0, 1.0)
        return work * .5 + kg * .5
    }

    /** Muscle for the 3D body moves from the starting shape towards the goal only with finished workouts. */
    fun muscleNow(p: Profile, history: List<Session>): Double {
        val need = timeline(p).lowWeeks * Planner.trainingDays(p).size
        val k = min(1.0, history.count { it.complete } / max(1.0, need.toDouble()))
        return p.now.muscle + (p.goal.muscle - p.now.muscle) * k
    }

    private fun r1(x: Double) = (x * 10).roundToInt() / 10.0
}
