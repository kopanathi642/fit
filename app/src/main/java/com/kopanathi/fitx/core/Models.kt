package com.kopanathi.fitx.core

import java.time.DayOfWeek
import java.time.LocalDate

/*
 * Everything the app knows about a person and their training.
 * Models turn into plain maps, so the same data goes to the phone's database and to Firestore.
 */

enum class Sex { MALE, FEMALE }

enum class Goal(val label: String) {
    LOSE_FAT("Lose fat"),
    BUILD_MUSCLE("Build muscle"),
    GET_STRONGER("Get stronger"),
    STAY_FIT("Stay fit"),
    STAMINA("Improve stamina"),
    FLEXIBILITY("Move better")
}

enum class Level(val label: String, val hint: String) {
    BEGINNER("Beginner", "New to training, or back after a long break"),
    INTERMEDIATE("Intermediate", "I train most weeks"),
    ADVANCED("Advanced", "I have trained regularly for years")
}

enum class Place(val label: String) { HOME("Home"), GYM("Gym") }

enum class Gear(val label: String) {
    MAT("Exercise mat"),
    DUMBBELLS("Dumbbells"),
    BENCH("Bench or sturdy step"),
    WALL("Free wall")
}

enum class Limit(val label: String) {
    KNEE("Knees"),
    LOWER_BACK("Lower back"),
    SHOULDER("Shoulders"),
    WRIST("Wrists"),
    ANKLE("Ankles"),
    NECK("Neck")
}

enum class Area(val label: String, val muscles: Set<String>) {
    CHEST("Chest", setOf("chest_upper", "chest_lower")),
    BACK("Back", setOf("lats", "traps", "lower_back")),
    SHOULDERS("Shoulders", setOf("shoulders")),
    ARMS("Arms", setOf("biceps", "triceps", "forearms")),
    CORE("Core", setOf("abs_upper", "abs_lower", "obliques")),
    GLUTES("Glutes", setOf("glutes", "hips")),
    LEGS("Legs", setOf("quads", "hamstrings", "adductors", "abductors", "calves"))
}

/** Body shapes a person can pick for "now" and "goal". Muscle feeds the 3D body; BMI is only a starting point for the target weight. */
enum class Physique(val label: String, val muscle: Double, val bmiMale: Double, val bmiFemale: Double) {
    SLIM("Slim", .28, 20.5, 19.8),
    LEAN("Lean", .52, 21.8, 20.6),
    AVERAGE("Average", .36, 24.0, 22.8),
    ATHLETIC("Athletic", .72, 23.4, 21.8),
    MUSCULAR("Muscular", .90, 25.6, 23.2),
    HEAVY("Heavy", .22, 30.0, 29.0);

    fun bmi(sex: Sex) = if (sex == Sex.MALE) bmiMale else bmiFemale

    companion object {
        val goals = listOf(SLIM, LEAN, AVERAGE, ATHLETIC, MUSCULAR)
    }
}

data class Profile(
    val name: String = "",
    val age: Int = 25,
    val sex: Sex = Sex.MALE,
    val heightCm: Int = 170,
    val weightKg: Double = 70.0,
    val now: Physique = Physique.AVERAGE,
    val goal: Physique = Physique.ATHLETIC,
    val targetKg: Double = 70.0,
    val goals: Set<Goal> = setOf(Goal.STAY_FIT),
    val focus: Set<Area> = emptySet(),
    val level: Level = Level.BEGINNER,
    val minutes: Int = 20,
    val place: Place = Place.HOME,
    val gear: Set<Gear> = setOf(Gear.MAT),
    val limits: Set<Limit> = emptySet(),
    val days: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
    val quiet: Boolean = false,
    val startedOn: String = "",
    val startKg: Double = 0.0,
    val seed: Int = 1
) {
    val bmi get() = weightKg / (heightCm / 100.0).let { it * it }

    fun toMap(): Map<String, Any?> = mapOf(
        "name" to name, "age" to age, "sex" to sex.name, "heightCm" to heightCm, "weightKg" to weightKg,
        "now" to now.name, "goal" to goal.name,
        "targetKg" to targetKg,
        "goals" to goals.map {
            it.name
        }.sorted(),
        "focus" to focus.map { it.name }.sorted(), "level" to level.name, "minutes" to minutes,
        "place" to place.name,
        "gear" to gear.map {
            it.name
        }.sorted(),
        "limits" to limits.map { it.name }.sorted(), "days" to days.map { it.value }.sorted(),
        "quiet" to quiet, "startedOn" to startedOn, "startKg" to startKg, "seed" to seed
    )

    companion object {
        fun of(m: Map<String, Any?>): Profile {
            val d = Profile()
            return Profile(
                m.str(
                    "name"
                ) ?: d.name,
                m.int(
                    "age"
                ) ?: d.age,
                enumOr(m.str("sex"), d.sex), m.int("heightCm") ?: d.heightCm, m.dbl("weightKg") ?: d.weightKg,
                enumOr(
                    m.str("now"),
                    d.now
                ),
                enumOr(
                    m.str("goal"),
                    d.goal
                ),
                m.dbl(
                    "targetKg"
                ) ?: d.targetKg,
                enums<Goal>(m["goals"]), enums<Area>(m["focus"]), enumOr(m.str("level"), d.level),
                m.int(
                    "minutes"
                ) ?: d.minutes,
                enumOr(m.str("place"), d.place), enums<Gear>(m["gear"]), enums<Limit>(m["limits"]),
                m.list("days").mapNotNull {
                    (it as? Number)?.toInt()
                }.filter {
                    it in 1..7
                }.map {
                    DayOfWeek.of(it)
                }.toSet(),
                m["quiet"] == true, m.str("startedOn") ?: "", m.dbl("startKg") ?: 0.0, m.int("seed") ?: 1
            )
        }
    }
}

enum class Source { CAMERA, MANUAL, TIMER }

/** One finished set. `quality` stays null unless the camera really measured the movement. */
data class SetLog(
    val exercise: String,
    val set: Int,
    val target: Int,
    val done: Int,
    val source: Source,
    val seconds: Int,
    val quality: Int? = null,
    val weightKg: Double = 0.0
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "exercise" to exercise,
        "set" to set,
        "target" to target,
        "done" to done,
        "source" to source.name,
        "seconds" to seconds,
        "quality" to quality,
        "weightKg" to weightKg
    )

    companion object {
        fun of(m: Map<String, Any?>) = SetLog(
            m.str("exercise") ?: "",
            m.int("set") ?: 1,
            m.int("target") ?: 0,
            m.int("done") ?: 0,
            enumOr(m.str("source"), Source.MANUAL),
            m.int("seconds") ?: 0,
            m.int("quality"),
            m.dbl("weightKg") ?: 0.0
        )
    }
}

enum class Effort(val label: String) { EASY("Too easy"), GOOD("Just right"), HARD("Hard"), TOO_HARD("Too hard") }

/** A finished workout. The id is the date for the assigned workout, so one day can never be rewarded twice. */
data class Session(
    val id: String,
    val date: String,
    val assigned: Boolean,
    val title: String,
    val sets: List<SetLog>,
    val plannedSets: Int,
    val activeSeconds: Int,
    val complete: Boolean,
    val effort: Effort? = null,
    val pain: Set<String> = emptySet(),
    val finishedAt: Long = 0L,
    val planned: List<String> = emptyList()
) {
    val reps get() = sets.filter { Catalog[it.exercise]?.timed != true }.sumOf { it.done }
    val cameraReps get() = sets.filter {
        it.source == Source.CAMERA && Catalog[it.exercise]?.timed != true
    }.sumOf { it.done }
    val quality: Int? get() = sets.mapNotNull { it.quality }.takeIf { it.isNotEmpty() }?.average()?.toInt()

    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id, "date" to date, "assigned" to assigned, "title" to title,
        "sets" to sets.map {
            it.toMap()
        },
        "plannedSets" to plannedSets,
        "activeSeconds" to activeSeconds, "complete" to complete, "effort" to effort?.name, "pain" to pain.sorted(),
        "finishedAt" to finishedAt, "planned" to planned
    )

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun of(m: Map<String, Any?>) = Session(
            m.str("id") ?: "", m.str("date") ?: "", m["assigned"] == true, m.str("title") ?: "",
            m.list("sets").mapNotNull {
                (it as? Map<String, Any?>)?.let(SetLog::of)
            },
            m.int("plannedSets") ?: 0, m.int("activeSeconds") ?: 0, m["complete"] == true,
            m.str("effort")?.let {
                enumOr(it, Effort.GOOD)
            },
            m.list(
                "pain"
            ).filterIsInstance<String>().toSet(),
            (m["finishedAt"] as? Number)?.toLong() ?: 0L,
            m.list(
                "planned"
            ).filterIsInstance<String>()
        )
    }
}

data class Weigh(val date: String, val kg: Double, val waistCm: Double? = null) {
    fun toMap(): Map<String, Any?> = mapOf("date" to date, "kg" to kg, "waistCm" to waistCm)

    companion object {
        fun of(m: Map<String, Any?>) = Weigh(m.str("date") ?: "", m.dbl("kg") ?: 0.0, m.dbl("waistCm"))
    }
}

fun Map<String, Any?>.str(k: String) = this[k] as? String

fun Map<String, Any?>.int(k: String) = (this[k] as? Number)?.toInt()

fun Map<String, Any?>.dbl(k: String) = (this[k] as? Number)?.toDouble()

fun Map<String, Any?>.list(k: String): List<Any?> = this[k] as? List<Any?> ?: emptyList()

inline fun <reified T : Enum<T>> enumOr(s: String?, d: T): T = enumValues<T>().firstOrNull { it.name == s } ?: d

inline fun <reified T : Enum<T>> enums(v: Any?): Set<T> =
    (v as? List<*>)?.mapNotNull { s -> enumValues<T>().firstOrNull { it.name == s } }?.toSet() ?: emptySet()

fun day(s: String): LocalDate = LocalDate.parse(s)

/** A small JSON reader and writer for the maps above. */
object Json {
    fun write(v: Any?): String = StringBuilder().also { put(it, v) }.toString()

    private fun put(b: StringBuilder, v: Any?) {
        when (v) {
            null -> b.append("null")
            is Boolean -> b.append(v)
            is Double -> b.append(if (v.isNaN() || v.isInfinite()) "null" else v.toString())
            is Float -> put(b, v.toDouble())
            is Number -> b.append(v)
            is Map<*, *> -> {
                b.append('{')
                v.entries.forEachIndexed { i, (k, x) ->
                    if (i > 0) b.append(',')
                    text(b, k.toString())
                    b.append(':')
                    put(b, x)
                }
                b.append('}')
            }
            is Iterable<*> -> {
                b.append('[')
                v.forEachIndexed { i, x ->
                    if (i > 0) b.append(',')
                    put(b, x)
                }
                b.append(']')
            }
            else -> text(b, v.toString())
        }
    }

    private fun text(b: StringBuilder, s: String) {
        b.append('"')
        for (c in s) {
            when (c) {
                '"' -> b.append("\\\"")
                '\\' -> b.append("\\\\")
                '\n' -> b.append("\\n")
                '\r' -> b.append("\\r")
                '\t' -> b.append("\\t")
                else -> if (c < ' ' || c == '\u2028' || c == '\u2029') b.append(
                    "\\u%04x".format(c.code)
                ) else b.append(c)
            }
        }
        b.append('"')
    }

    @Suppress("UNCHECKED_CAST")
    fun map(s: String): Map<String, Any?> = read(s) as? Map<String, Any?> ?: emptyMap()

    fun read(s: String): Any? {
        val p = P(s)
        val v = p.value()
        p.ws()
        require(p.i == s.length) { "Unexpected text at ${p.i}" }
        return v
    }

    private class P(val s: String) {
        var i = 0

        fun ws() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun value(): Any? {
            ws()
            return when (val c = s[i]) {
                '{' -> {
                    i++
                    val m = LinkedHashMap<String, Any?>()
                    ws()
                    if (s[i] == '}') {
                        i++
                        return m
                    }
                    while (true) {
                        ws()
                        val k = str()
                        ws()
                        eat(':')
                        m[k] = value()
                        ws()
                        if (s[i++] == '}') break
                        require(s[i - 1] == ',')
                    }
                    m
                }
                '[' -> {
                    i++
                    val l = ArrayList<Any?>()
                    ws()
                    if (s[i] == ']') {
                        i++
                        return l
                    }
                    while (true) {
                        l.add(value())
                        ws()
                        if (s[i++] == ']') break
                        require(s[i - 1] == ',')
                    }
                    l
                }
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> {
                    require(c == '-' || c.isDigit()) { "Unexpected '$c' at $i" }
                    val a = i
                    while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
                    val n = s.substring(a, i)
                    if (n.any { it in ".eE" }) n.toDouble() else n.toLong()
                }
            }
        }

        fun lit(w: String, v: Any?): Any? {
            require(s.startsWith(w, i))
            i += w.length
            return v
        }

        fun eat(c: Char) {
            require(s[i] == c) { "Expected '$c' at $i" }
            i++
        }

        fun str(): String {
            eat('"')
            val b = StringBuilder()
            while (s[i] != '"') {
                var c = s[i++]
                if (c == '\\') {
                    c = s[i++]
                    when (c) {
                        'n' -> b.append('\n')
                        't' -> b.append('\t')
                        'r' -> b.append('\r')
                        'b' -> b.append('\b')
                        'f' -> b.append('\u000c')
                        'u' -> {
                            b.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> b.append(c)
                    }
                } else b.append(c)
            }
            i++
            return b.toString()
        }
    }
}
