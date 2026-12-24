package com.kopanathi.fitx

import com.kopanathi.fitx.core.*
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PlanTest {
    private val mon = LocalDate.of(2026, 12, 28)
    private val me =
        Profile(
            name = "Bhargav", age = 22, heightCm = 172, weightKg = 78.0, targetKg = 70.0, goal = Physique.ATHLETIC,
            goals = setOf(
                Goal.LOSE_FAT,
                Goal.BUILD_MUSCLE
            ),
            gear = setOf(Gear.MAT, Gear.DUMBBELLS), startedOn = "2026-12-28", startKg = 78.0, seed = 7
        )

    private fun finish(
        w: Workout,
        effort: Effort = Effort.GOOD,
        part: Double = 1.0,
        pain: Set<String> = emptySet(),
        quality: Int? = 90
    ) = Session(
        w.date, w.date, w.assigned, w.title,
        w.main.flatMap { i ->
            (1..i.sets).map { SetLog(i.id, it, i.target, (i.target * part).toInt(), Source.CAMERA, 40, quality) }
        },
        w.sets, 900, true, effort, pain, day(w.date).toEpochDay() * 86_400_000
    )

    @Test fun everyMoveInTheLibraryIsComplete() {
        val ids = Catalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (e in Catalog.all) {
            assertTrue(
                e.id,
                e.steps.size >= 3 && e.mistakes.isNotEmpty() && e.breathing.isNotBlank() && e.purpose.isNotBlank()
            )
            assertTrue(e.id, e.muscles.all { it in Catalog.muscleNames })
            listOfNotNull(e.easier, e.harder).forEach { assertNotNull("${e.id} -> $it", Catalog[it]) }
        }
        for (m in Catalog.muscleNames.keys) assertTrue("nothing trains $m", Catalog.forMuscle(m).isNotEmpty())
    }

    @Test fun plansFitTheTimeGearAndLimits() {
        for (min in listOf(10, 20, 30, 45, 60)) {
            for (lv in Level.values()) {
                for (gear in listOf(
                    emptySet(),
                    setOf(Gear.MAT),
                    setOf(Gear.MAT, Gear.DUMBBELLS),
                    Gear.values().toSet()
                )) {
                    for (lim in listOf(
                        emptySet(),
                        setOf(Limit.KNEE),
                        setOf(Limit.WRIST, Limit.SHOULDER),
                        setOf(Limit.LOWER_BACK)
                    )) {
                        for (d in 0L..6L) {
                            val p = me.copy(
                                minutes = min,
                                level = lv,
                                gear = gear,
                                limits = lim,
                                days = DayOfWeek.values().toSet(),
                                quiet = d % 2 == 0L
                            )
                            val w = Planner.workout(p, mon.plusDays(d), emptyList())
                            val tag = "$min $lv $gear $lim $d ${w.main.map { it.id }}"
                            assertTrue(tag, w.main.isNotEmpty() && w.warm.isNotEmpty())
                            assertTrue("$tag takes ${w.minutes}", w.minutes <= min * 1.25 + 3)
                            assertEquals(tag, w.main.size, w.main.map { it.id }.toSet().size)
                            for (i in w.main) {
                                assertTrue("$tag ${i.id}", Catalog.usable(i.ex, p))
                                assertTrue(
                                    "$tag ${i.id}",
                                    i.target in i.ex.range.first..i.ex.range.last + 1 && i.sets in 1..4
                                )
                                if (p.quiet) assertFalse(tag, i.ex.noisy)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun peopleGetDifferentWorkouts() {
        val a = (1..12).map { s ->
            Planner.workout(
                me.copy(seed = s * 7919, minutes = 30, level = Level.INTERMEDIATE),
                mon,
                emptyList()
            ).main.map {
                it.id
            }
        }
        assertTrue("${a.toSet().size}", a.toSet().size >= 3)
        val w1 = Planner.workout(me, mon, emptyList()).main.map { it.id }
        val w2 = Planner.workout(me, mon.plusDays(2), emptyList()).main.map { it.id }
        assertNotEquals(w1, w2)
    }

    @Test fun samePersonSameDaySamePlan() =
        assertEquals(Planner.workout(me, mon, emptyList()), Planner.workout(me, mon, emptyList()))

    @Test fun goodWorkMakesTheNextOneHarder() {
        val w = Planner.workout(me, mon, emptyList())
        val id = w.main.first().id
        val before = w.main.first().target
        val h = listOf(finish(w))
        val g = Planner.progress(Catalog.need(id), me, h)
        assertTrue(g.target > before || g.sets > w.main.first().sets)
        assertTrue(g.note.contains("last time"))
    }

    @Test fun failedOrPainfulWorkIsMadeEasier() {
        val w = Planner.workout(me.copy(level = Level.INTERMEDIATE), mon, emptyList())
        val i = w.main.first()
        val p = me.copy(level = Level.INTERMEDIATE)
        assertTrue(Planner.progress(i.ex, p, listOf(finish(w, part = .5))).target <= i.target)
        val hurt = finish(w, pain = setOf(i.id))
        val next = Planner.workout(p, mon.plusDays(7), listOf(hurt))
        assertTrue(next.main.none { it.id == i.id })
        assertTrue(next.why.any { it.contains("pain") })
    }

    @Test fun poorFormHoldsTheLevel() {
        val w = Planner.workout(me, mon, emptyList())
        val i = w.main.first()
        assertEquals(i.target, Planner.progress(i.ex, me, listOf(finish(w, quality = 45))).target)
    }

    @Test fun theCoachExplainsAndListens() {
        val w = Planner.workout(
            me.copy(limits = setOf(Limit.KNEE)),
            mon,
            emptyList(),
            Today(Energy.LOW, 10, noGear = true, quiet = true, sore = setOf(Area.CHEST))
        )
        assertTrue(w.why.size >= 4)
        assertTrue(w.minutes <= 14)
        assertTrue(w.main.none { Gear.DUMBBELLS in it.ex.gear || it.ex.primary.any { m -> m in Area.CHEST.muscles } })
        assertTrue(w.why.any { it.contains("knees") })
    }

    @Test fun oneRestDayAlwaysStays() {
        assertEquals(6, Planner.trainingDays(me.copy(days = DayOfWeek.values().toSet())).size)
        assertFalse(Planner.isTraining(me.copy(days = DayOfWeek.values().toSet()), mon.plusDays(6)))
    }

    @Test fun targetsStayHealthy() {
        val slim = me.copy(weightKg = 50.0, heightCm = 172, goal = Physique.SLIM)
        assertTrue(Goals.clampTarget(slim, 40.0) >= 18.5 * 1.72 * 1.72 - .1)
        assertTrue(Goals.suggest(me.copy(weightKg = 140.0)) >= 111.9)
        val t = Goals.timeline(me)
        assertTrue(t.weeklyKg >= -.71 && t.lowWeeks >= 8 && t.highWeeks > t.lowWeeks)
    }

    @Test fun goalProgressNeedsRealWork() {
        assertEquals(0.0, Goals.progress(me, emptyList(), emptyList()), .001)
        assertEquals(me.now.muscle, Goals.muscleNow(me, emptyList()), .001)
        val h = (0L..9L).map { finish(Planner.workout(me, mon.plusDays(it * 2), emptyList())) }
        assertTrue(Goals.muscleNow(me, h) > me.now.muscle)
        assertTrue(Goals.progress(me, h, listOf(Weigh("2027-01-10", 75.0))) > .15)
    }

    @Test fun swapsAreUsable() {
        for (e in Catalog.all.filter {
            it.pattern !in setOf(Pattern.WARM, Pattern.STRETCH)
        }) {
            Planner.swaps(e.id, me).forEach { assertTrue(Catalog.usable(it, me)) }
        }
    }

    @Test fun dataSurvivesSaving() {
        val w = Planner.workout(me, mon, emptyList())
        val s = finish(w, pain = setOf("squat"))
        assertEquals(me, Profile.of(Json.map(Json.write(me.toMap()))))
        assertEquals(s, Session.of(Json.map(Json.write(s.toMap()))))
        assertEquals(w, Workout.of(Json.map(Json.write(w.toMap()))))
        assertEquals(
            mapOf("a" to "q\"\\\n\u0915", "b" to listOf(1L, -2.5, null, true)),
            Json.map(Json.write(mapOf("a" to "q\"\\\n\u0915", "b" to listOf(1, -2.5, null, true))))
        )
    }
}
