package com.kopanathi.fitx.core

import java.time.DayOfWeek
import java.time.LocalDate

/** The training days that were in force from a date on. Changing your plan never rewrites the past. */
data class Schedule(val from: String, val days: Set<DayOfWeek>) {
    fun toMap(): Map<String, Any?> = mapOf("from" to from, "days" to days.map { it.value }.sorted())

    companion object {
        fun of(m: Map<String, Any?>) = Schedule(
            m.str("from") ?: "2000-01-01",
            m.list("days").mapNotNull {
                (it as? Number)?.toInt()
            }.filter { it in 1..7 }.map { DayOfWeek.of(it) }.toSet()
        )
    }
}

enum class DayState { DONE, REST, SAVED, MISSED, TODAY, FUTURE, NONE }

data class Streak(
    val current: Int,
    val best: Int,
    val savers: Int,
    val doneToday: Boolean,
    val restToday: Boolean,
    val atRisk: Boolean,
    val days: Map<LocalDate, DayState>
)

object Streaks {
    const val MAX_SAVERS = 2
    const val SAVER_EVERY = 8

    private fun plan(s: List<Schedule>, d: LocalDate): Set<DayOfWeek> =
        s.filter { it.from <= d.toString() }.maxByOrNull { it.from }?.days ?: emptySet()

    /**
     * A streak is the number of planned workouts finished in a row. Planned rest days keep it alive.
     * It is always worked out from the finished sessions, so it cannot be raised by tapping twice.
     */
    fun of(sessions: List<Session>, schedule: List<Schedule>, today: LocalDate, hour: Int = 12): Streak {
        val done = sessions.filter { it.assigned && it.complete }.map { it.date }.toSet()
        val states = LinkedHashMap<LocalDate, DayState>()
        val first = schedule.minOfOrNull {
            it.from
        }?.let { day(it) } ?: return Streak(0, 0, 0, false, true, false, emptyMap())
        var run = 0
        var best = 0
        var savers = 0
        var since = 0
        var d = first
        while (!d.isAfter(today)) {
            val finished = d.toString() in done
            val planned = d.dayOfWeek in plan(schedule, d)
            when {
                finished -> {
                    run++
                    since++
                    best = maxOf(best, run)
                    if (since == SAVER_EVERY) {
                        since = 0
                        if (savers < MAX_SAVERS) savers++
                    }
                    states[d] = DayState.DONE
                }
                !planned -> states[d] = DayState.REST
                d == today -> states[d] = DayState.TODAY
                savers > 0 && run > 0 -> {
                    savers--
                    states[d] = DayState.SAVED
                }
                else -> {
                    run = 0
                    since = 0
                    states[d] = DayState.MISSED
                }
            }
            d = d.plusDays(1)
        }
        val now = states[today]
        return Streak(
            run,
            best,
            savers,
            now == DayState.DONE,
            now == DayState.REST,
            now == DayState.TODAY && run > 0 && hour >= 17,
            states
        )
    }
}

enum class Tier(val label: String, val from: Int) {
    ROOKIE("Rookie", 0),
    BRONZE("Bronze", 400),
    SILVER("Silver", 1200),
    GOLD("Gold", 2600),
    PLATINUM("Platinum", 4800),
    DIAMOND("Diamond", 8000),
    ELITE("Elite", 12500),
    MASTER("Master", 18500),
    GRANDMASTER("Grandmaster", 26500),
    LEGEND("Legend", 37000);

    val next get() = values().getOrNull(ordinal + 1)

    companion object {
        fun of(points: Int) = values().last { points >= it.from }
    }
}

data class Score(val points: Int, val tier: Tier, val toNext: Int, val part: Float)

/** Points come from showing up. Harder or longer workouts earn nothing extra, so nobody is pushed to overdo it. */
object Ranks {
    fun score(sessions: List<Session>, schedule: List<Schedule>, today: LocalDate): Score {
        var points = 0
        val done = sessions.filter { it.assigned && it.complete }.distinctBy { it.date }.sortedBy { it.date }
        for (s in done) {
            points += 60 + minOf(
                Streaks.of(
                    done.filter {
                        it.date <= s.date
                    },
                    schedule,
                    day(s.date)
                ).current,
                10
            ) * 4
        }
        val weeks = done.groupBy { day(it.date).with(DayOfWeek.MONDAY) }
        for ((monday, l) in weeks) {
            val need = (0L..6L).map {
                monday.plusDays(it)
            }.filter { d ->
                d.dayOfWeek in (schedule.filter { it.from <= d.toString() }.maxByOrNull { it.from }?.days ?: emptySet())
            }
            if (need.isNotEmpty() &&
                monday.plusDays(6) <= today.plusDays(6) &&
                need.all { d ->
                    l.any { it.date == d.toString() }
                }
            ) points += 100
        }
        val t = Tier.of(points)
        val n = t.next
        return Score(
            points,
            t,
            (n?.from ?: points) - points,
            if (n == null) 1f else (points - t.from).toFloat() / (n.from - t.from)
        )
    }
}

data class Badge(val id: String, val title: String, val text: String, val earned: Boolean, val have: Int, val need: Int)

object Badges {
    fun all(sessions: List<Session>, streak: Streak, weights: List<Weigh>): List<Badge> {
        val done = sessions.filter { it.complete }
        val reps = sessions.sumOf { it.cameraReps }
        val push = sessions.flatMap {
            it.sets
        }.filter { it.exercise in setOf("pushup", "close_pushup") }.maxOfOrNull { it.done } ?: 0
        val clean = done.count { (it.quality ?: 0) >= 85 }
        val plank = sessions.flatMap { it.sets }.filter { it.exercise == "plank" }.maxOfOrNull { it.done } ?: 0

        fun b(id: String, t: String, x: String, have: Int, need: Int) =
            Badge(id, t, x, have >= need, minOf(have, need), need)
        return listOf(
            b(
                "first",
                "First step",
                "Finish your first workout",
                done.size,
                1
            ),
            b(
                "streak3",
                "Three in a row",
                "Finish 3 planned workouts in a row",
                streak.best,
                3
            ),
            b("streak7", "Lucky seven", "Finish 7 planned workouts in a row", streak.best, 7),
            b(
                "streak14",
                "Unbroken",
                "Finish 14 planned workouts in a row",
                streak.best,
                14
            ),
            b(
                "streak30",
                "Iron habit",
                "Finish 30 planned workouts in a row",
                streak.best,
                30
            ),
            b(
                "ten",
                "Regular",
                "Finish 10 workouts",
                done.size,
                10
            ),
            b("fifty", "Committed", "Finish 50 workouts", done.size, 50),
            b(
                "cam100",
                "On camera",
                "Do 100 reps counted by the camera",
                reps,
                100
            ),
            b(
                "cam1000",
                "Thousand club",
                "Do 1,000 reps counted by the camera",
                reps,
                1000
            ),
            b("clean5", "Clean mover", "Score 85 or more for form in 5 workouts", clean, 5),
            b(
                "push10",
                "Ten strong",
                "Do 10 push-ups in one set",
                push,
                10
            ),
            b(
                "plank60",
                "Rock solid",
                "Hold a plank for 60 seconds",
                plank,
                60
            ),
            b("log4", "Honest tracker", "Log your weight 4 times", weights.size, 4)
        )
    }
}

/** Rules that decide if a workout really happened. */
object Proof {
    /** The shortest believable time for a set that is typed in by hand. */
    fun minSeconds(e: Exercise, reps: Int): Int =
        if (e.timed) reps else maxOf(4, (reps * minOf(e.repSeconds, 2.0) * .6).toInt())

    fun manualProblem(e: Exercise, reps: Int, elapsed: Int): String? = when {
        reps <= 0 -> "Enter how many you did."
        reps > maxOf(e.range.last * 3, 60) -> "That is more than this exercise allows in one set."
        elapsed < minSeconds(e, reps) -> "That was very quick. Do the set, then save it."
        else -> null
    }

    const val PART_NEEDED = .8

    fun complete(w: Workout, sets: List<SetLog>): Boolean {
        val need = w.main.flatMap { i -> (1..i.sets).map { i.id to it } }
        if (need.isEmpty()) return false
        val ok = need.count { (id, n) -> sets.any { it.exercise == id && it.set == n && it.done >= it.target * .6 } }
        return ok >= kotlin.math.ceil(need.size * PART_NEEDED)
    }
}
