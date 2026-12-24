package com.kopanathi.fitx.data

import com.kopanathi.fitx.core.Json
import com.kopanathi.fitx.core.Lang
import com.kopanathi.fitx.core.Profile
import com.kopanathi.fitx.core.Run
import com.kopanathi.fitx.core.Schedule
import com.kopanathi.fitx.core.Session
import com.kopanathi.fitx.core.Style
import com.kopanathi.fitx.core.Weigh
import com.kopanathi.fitx.core.Workout
import com.kopanathi.fitx.core.dbl
import com.kopanathi.fitx.core.enumOr
import com.kopanathi.fitx.core.int
import com.kopanathi.fitx.core.list
import com.kopanathi.fitx.core.str
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How the person's 3D character looks. Height, weight and muscle always come from the profile and history. */
data class Look(
    val skin: String = "#b98056",
    val hair: String = "textured",
    val hairColor: String = "#17110d",
    val beard: String = "none",
    val eye: String = "#4a2f1c",
    val head: String = "oval",
    val face: Double = .5,
    val top: String = "tshirt",
    val topColor: String = "#141a26",
    val bottom: String = "shorts",
    val bottomColor: String = "#0d1119",
    val trim: String = "#b4f656",
    val shoe: String = "#e9edf2",
    val sliders: Map<String, Double> = emptyMap()
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "skin" to skin, "hair" to hair, "hairColor" to hairColor, "beard" to beard, "eye" to eye, "head" to head,
        "face" to face, "top" to top, "topColor" to topColor, "bottom" to bottom, "bottomColor" to bottomColor,
        "trim" to trim, "shoe" to shoe, "shoeSole" to trim, "sliders" to sliders
    )

    companion object {
        fun start(female: Boolean) =
            if (female) Look(hair = "ponytail", top = "tank", bottom = "leggings", bottomColor = "#141a26") else Look()

        fun of(m: Map<String, Any?>): Look {
            val d = Look()

            fun s(k: String, x: String) = m.str(k) ?: x
            return Look(
                s(
                    "skin",
                    d.skin
                ),
                s(
                    "hair",
                    d.hair
                ),
                s(
                    "hairColor",
                    d.hairColor
                ),
                s(
                    "beard",
                    d.beard
                ),
                s(
                    "eye",
                    d.eye
                ),
                s(
                    "head",
                    d.head
                ),
                m.dbl(
                    "face"
                ) ?: d.face,
                s(
                    "top",
                    d.top
                ),
                s(
                    "topColor",
                    d.topColor
                ),
                s("bottom", d.bottom), s("bottomColor", d.bottomColor), s("trim", d.trim), s("shoe", d.shoe),
                (m["sliders"] as? Map<*, *>)?.entries?.mapNotNull { (k, v) ->
                    (v as? Number)?.let { k.toString() to it.toDouble() }
                }?.toMap() ?: emptyMap()
            )
        }
    }
}

/** Choices about the coach, the gym and the app. */
data class Settings(
    val gym: String = "lab",
    val light: Double = 1.0,
    val accent: String = "",
    val trainer: String = "me",
    val lang: Lang = Lang.EN,
    val style: Style = Style.FRIENDLY,
    val femaleVoice: Boolean = true,
    val rate: Double = 1.0,
    val volume: Double = 1.0,
    val silent: Boolean = false,
    val countAloud: Boolean = true,
    val remind: Boolean = false,
    val remindAt: Int = 18 * 60,
    val favourites: Set<String> = emptySet(),
    val frontCamera: Boolean = true,
    val cameraNoticeSeen: Boolean = false
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "gym" to gym, "light" to light, "accent" to accent, "trainer" to trainer, "lang" to lang.name,
        "style" to style.name, "femaleVoice" to femaleVoice, "rate" to rate, "volume" to volume, "silent" to silent,
        "countAloud" to countAloud,
        "remind" to remind, "remindAt" to remindAt, "favourites" to favourites.sorted(), "frontCamera" to frontCamera,
        "cameraNoticeSeen" to cameraNoticeSeen
    )

    companion object {
        fun of(m: Map<String, Any?>): Settings {
            val d = Settings()
            return Settings(
                m.str(
                    "gym"
                ) ?: d.gym,
                m.dbl(
                    "light"
                ) ?: d.light,
                m.str(
                    "accent"
                ) ?: "",
                m.str(
                    "trainer"
                ) ?: d.trainer,
                enumOr(
                    m.str("lang"),
                    d.lang
                ),
                enumOr(
                    m.str("style"),
                    d.style
                ),
                m["femaleVoice"] != false, m.dbl("rate") ?: 1.0, m.dbl("volume") ?: 1.0,
                m["silent"] == true, m["countAloud"] != false, m["remind"] == true,
                m.int(
                    "remindAt"
                ) ?: d.remindAt,
                m.list(
                    "favourites"
                ).filterIsInstance<String>().toSet(),
                m["frontCamera"] != false, m["cameraNoticeSeen"] == true
            )
        }
    }
}

/** All of one person's data, as the screens see it. */
data class State(
    val ready: Boolean = false,
    val owner: String = Store.LOCAL,
    val profile: Profile? = null,
    val look: Look = Look(),
    val settings: Settings = Settings(),
    val sessions: List<Session> = emptyList(),
    val weights: List<Weigh> = emptyList(),
    val schedule: List<Schedule> = emptyList(),
    val plans: Map<String, Workout> = emptyMap(),
    val run: Run? = null
)

class Store(private val docs: Docs) {
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val lock = Mutex()

    /** Called after every change that should reach the cloud. */
    var onChange: () -> Unit = {}

    suspend fun load(owner: String) = lock.withLock { _state.value = read(owner, docs.all(owner)) }

    private fun read(owner: String, all: List<Doc>): State {
        fun one(kind: String) = all.firstOrNull { it.kind == kind }?.let { Json.map(it.json) }

        fun <T> many(kind: String, f: (Map<String, Any?>) -> T) =
            all.filter { it.kind == kind }.mapNotNull { d -> runCatching { f(Json.map(d.json)) }.getOrNull() }
        val p = one("profile")?.let(Profile::of)
        return State(
            true, owner, p,
            one(
                "look"
            )?.let(
                Look::of
            ) ?: Look.start(
                p?.sex == com.kopanathi.fitx.core.Sex.FEMALE
            ),
            one("settings")?.let(Settings::of) ?: Settings(),
            many("session", Session::of).sortedBy {
                it.finishedAt
            },
            many("weigh", Weigh::of).sortedBy { it.date },
            many("schedule", Schedule::of).sortedBy {
                it.from
            },
            many("plan", Workout::of).associateBy(::planKey),
            one("run")?.let {
                runCatching { Run.of(it) }.getOrNull()
            }
        )
    }

    private suspend fun save(kind: String, id: String, map: Map<String, Any?>, sync: Boolean = true) {
        docs.put(Doc(_state.value.owner, kind, id, Json.write(map), System.currentTimeMillis(), sync))
        if (sync) onChange()
    }

    suspend fun profile(p: Profile, today: String) = lock.withLock {
        save("profile", "me", p.toMap())
        val days = com.kopanathi.fitx.core.Planner.trainingDays(p)
        val s = _state.value.schedule
        if (s.lastOrNull()?.days != days) {
            val n = Schedule(today, days)
            save("schedule", today, n.toMap())
            _state.value = _state.value.copy(schedule = s.filter { it.from != today } + n)
        }
        _state.value = _state.value.copy(profile = p)
    }

    suspend fun look(l: Look) = lock.withLock {
        save("look", "me", l.toMap())
        _state.value = _state.value.copy(look = l)
    }

    suspend fun settings(f: (Settings) -> Settings) = lock.withLock {
        val s = f(_state.value.settings)
        save("settings", "me", s.toMap())
        _state.value = _state.value.copy(settings = s)
    }

    suspend fun weigh(w: Weigh) = lock.withLock {
        save("weigh", w.date, w.toMap())
        _state.value = _state.value.copy(
            weights = (
                _state.value.weights.filter {
                    it.date != w.date
                } + w
                ).sortedBy { it.date }
        )
    }

    /** The plan for a day is fixed once shown, so it stays the same until the person changes something. */
    suspend fun plan(w: Workout) = lock.withLock {
        save("plan", planKey(w), w.toMap(), sync = false)
        _state.value = _state.value.copy(plans = _state.value.plans + (planKey(w) to w))
    }

    suspend fun run(r: Run?) = lock.withLock {
        if (r == null) docs.put(
            Doc(_state.value.owner, "run", "now", "{}", System.currentTimeMillis(), dirty = false, deleted = true)
        ) else save("run", "now", r.toMap(), sync = false)
        _state.value = _state.value.copy(run = r)
    }

    /** One entry per workout. Saving it again can only add sets or time, so a reward is never given twice. */
    suspend fun finish(s: Session): Boolean = lock.withLock {
        val have = _state.value.sessions.firstOrNull { it.id == s.id }
        if (have != null &&
            (have.sets.size > s.sets.size || have.sets.size == s.sets.size && have.activeSeconds >= s.activeSeconds)
        ) return@withLock false
        save("session", s.id, s.toMap())
        _state.value = _state.value.copy(
            sessions = (
                _state.value.sessions.filter {
                    it.id != s.id
                } + s
                ).sortedBy { it.finishedAt }
        )
        true
    }

    /** A workout left open on an earlier day, or an extra one that was cut off, goes into the history with the sets that were done. */
    suspend fun tidy(today: String) {
        val r = _state.value.run ?: return
        if (r.workout.assigned && r.workout.date == today) return
        val now = System.currentTimeMillis()
        if (r.sets.isNotEmpty()) finish(r.session(null, emptySet(), now, "extra-$now"))
        run(null)
    }

    suspend fun rate(id: String, f: (Session) -> Session) = lock.withLock {
        val s = _state.value.sessions.firstOrNull { it.id == id } ?: return@withLock
        val n = f(s)
        save("session", id, n.toMap())
        _state.value = _state.value.copy(sessions = _state.value.sessions.map { if (it.id == id) n else it })
    }

    suspend fun wipe(owner: String) = lock.withLock {
        docs.wipe(owner)
        if (_state.value.owner == owner) _state.value = State(true, owner)
    }

    /** Moves what someone did before signing in into their account. Data already in the account wins. */
    suspend fun adopt(from: String, to: String) = lock.withLock {
        val mine = docs.all(from)
        if (mine.isEmpty()) return@withLock
        val have = docs.all(to).map { it.kind to it.id }.toSet()
        docs.putAll(
            mine.filter {
                (it.kind to it.id) !in have
            }.map { it.copy(owner = to, dirty = it.kind !in LOCAL_ONLY) }
        )
        docs.wipe(from)
    }

    suspend fun export(): String {
        val s = _state.value
        return Json.write(
            mapOf(
                "app" to "FitX",
                "profile" to s.profile?.toMap(),
                "character" to s.look.toMap(),
                "settings" to s.settings.toMap(),
                "workouts" to s.sessions.map {
                    it.toMap()
                },
                "measurements" to s.weights.map { it.toMap() },
                "schedule" to s.schedule.map { it.toMap() }
            )
        )
    }

    companion object {
        const val LOCAL = "local"
        val LOCAL_ONLY = setOf("run", "plan")

        fun planKey(w: Workout) = if (w.assigned) w.date else "${w.date}-extra"
    }
}
