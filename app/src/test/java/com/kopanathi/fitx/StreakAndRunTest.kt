package com.kopanathi.fitx

import com.kopanathi.fitx.core.*
import java.time.DayOfWeek.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class StreakAndRunTest {
    private val mon = LocalDate.of(2026, 12, 28)
    private val mwf = listOf(Schedule("2026-12-28", setOf(MONDAY, WEDNESDAY, FRIDAY)))

    private fun done(d: LocalDate, assigned: Boolean = true, complete: Boolean = true) =
        Session(if (assigned) d.toString() else "x$d", d.toString(), assigned, "t", emptyList(), 6, 600, complete)

    private fun d(n: Long) = mon.plusDays(n)

    @Test fun restDaysKeepTheStreak() {
        val s = Streaks.of(listOf(done(d(0)), done(d(2)), done(d(4))), mwf, d(6))
        assertEquals(3, s.current)
        assertTrue(s.restToday)
        assertFalse(s.atRisk)
        assertEquals(DayState.REST, s.days[d(1)])
    }

    @Test fun aMissedDayEndsIt() {
        val s = Streaks.of(listOf(done(d(0)), done(d(4))), mwf, d(5))
        assertEquals(1, s.current)
        assertEquals(1, s.best)
        assertEquals(DayState.MISSED, s.days[d(2)])
    }

    @Test fun todayIsNotMissedYet() {
        val s = Streaks.of(listOf(done(d(0))), mwf, d(2), 18)
        assertEquals(1, s.current)
        assertTrue(s.atRisk)
        assertFalse(Streaks.of(listOf(done(d(0))), mwf, d(2), 9).atRisk)
    }

    @Test fun sameDayTwiceCountsOnce() {
        val s = Streaks.of(listOf(done(d(0)), done(d(0)), done(d(0))), mwf, d(0))
        assertEquals(1, s.current)
        assertEquals(
            Ranks.score(listOf(done(d(0))), mwf, d(0)).points,
            Ranks.score(listOf(done(d(0)), done(d(0))), mwf, d(0)).points
        )
    }

    @Test fun extrasAndUnfinishedDoNotCount() {
        val s = Streaks.of(listOf(done(d(0), assigned = false), done(d(2), complete = false)), mwf, d(3))
        assertEquals(0, s.current)
        assertEquals(0, Ranks.score(listOf(done(d(0), assigned = false)), mwf, d(3)).points)
    }

    @Test fun saversAreEarnedAndUsed() {
        val days = (0L..40L).map { d(it) }.filter { it.dayOfWeek in mwf[0].days }
        val eight = days.take(8).map { done(it) }
        assertEquals(1, Streaks.of(eight, mwf, days[7]).savers)
        val s = Streaks.of(eight + done(days[9]), mwf, days[9])
        assertEquals(DayState.SAVED, s.days[days[8]])
        assertEquals(9, s.current)
        assertEquals(0, s.savers)
    }

    @Test fun changingThePlanDoesNotRewriteThePast() {
        val plan = mwf + Schedule("2027-01-04", setOf(TUESDAY))
        val s = Streaks.of(listOf(done(d(0)), done(d(2)), done(d(4)), done(d(8))), plan, d(9))
        assertEquals(4, s.current)
    }

    @Test fun ranksRewardShowingUp() {
        val days = (0L..200L).map { d(it) }.filter { it.dayOfWeek in mwf[0].days }
        var last = -1
        for (n in listOf(1, 3, 10, 30, 80)) {
            val p = Ranks.score(days.take(n).map { done(it) }, mwf, days[n - 1]).points
            assertTrue(p > last)
            last = p
        }
        assertEquals(Tier.ROOKIE, Tier.of(0))
        assertEquals(Tier.LEGEND, Tier.of(99_999))
    }

    private val w =
        Workout(
            "2026-12-28",
            "Test",
            listOf(Item("march", 1, 3, 0), Item("arm_circles", 1, 2, 0)),
            listOf(Item("squat", 2, 8, 10), Item("plank", 1, 20, 0), Item("curl", 2, 10, 5)),
            listOf(Item("cobra", 1, 2, 0)),
            emptyList()
        )

    private fun Run.ticks(n: Int): Run {
        var r = this
        repeat(n) { r = r.tick() }
        return r
    }

    @Test fun aWholeWorkoutRunsToTheEnd() {
        var r = Run(w).begin(true)
        assertEquals(Phase.CAMERA, r.phase)
        r = r.cameraReady()
        assertEquals("march", r.item!!.id)
        r = r.ticks(5)
        assertEquals(Phase.DEMO, r.phase)
        r = r.ticks(Run.DEMO_SECONDS)
        assertEquals(Phase.PRACTICE, r.phase)
        r = r.next()
        assertEquals(Phase.WORK, r.phase)
        r = r.ticks(20).finishSet(8, Source.CAMERA, 88)
        assertEquals(Phase.REST, r.phase)
        r = r.ticks(10)
        assertEquals(Phase.WORK, r.phase)
        assertEquals(2, r.set)
        r = r.ticks(20).finishSet(8, Source.CAMERA, 90)
        assertEquals("plank", r.item!!.id)
        r = r.next()
        assertEquals(Phase.DEMO, r.phase)
        r = r.next()
        assertEquals(Phase.WORK, r.phase)
        r = r.ticks(20).finishSet(20, Source.TIMER)
        assertEquals("curl", r.item!!.id)
        r = r.next().next()
        r = r.ticks(15).finishSet(10, Source.MANUAL)
        r = r.next().ticks(12).finishSet(10, Source.MANUAL)
        assertEquals(Phase.COOL, r.phase)
        assertTrue(r.complete)
        r = r.ticks(2)
        assertEquals(Phase.DONE, r.phase)
        val s = r.session(Effort.GOOD, emptySet(), 1L, "e")
        assertTrue(s.complete)
        assertEquals("2026-12-28", s.id)
        assertEquals(16, s.cameraReps)
    }

    @Test fun aSetCannotBeSavedTwice() {
        val r = Run(w, phase = Phase.WORK, clock = 30).finishSet(8, Source.MANUAL)
        assertEquals(1, r.sets.size)
        assertEquals(1, r.finishSet(8, Source.MANUAL).sets.size)
        assertEquals(1, r.copy(phase = Phase.WORK, at = 0, set = 1).finishSet(8, Source.MANUAL).sets.size)
    }

    @Test fun watchingAVideoCompletesNothing() {
        val r = Run(w).begin(false).ticks(4000)
        assertEquals(0, r.sets.size)
        assertFalse(r.complete)
        assertEquals(Phase.WORK, r.phase)
    }

    @Test fun continuingWithTheCameraAsksForThePictureFirst() {
        val half = Run(w).begin(false).next().next().next().ticks(20).finishSet(8, Source.MANUAL)
        assertEquals(Phase.REST, half.phase)
        val back = Run.of(Json.map(Json.write(half.toMap())))!!.resume(withCamera = true)
        assertEquals(Phase.CAMERA, back.phase)
        assertEquals("no time runs before the camera is ready", back, back.ticks(30))
        val go = back.cameraReady()
        assertEquals(Phase.DEMO, go.phase)
        assertEquals("squat", go.item!!.id)
        assertEquals(2, go.set)
        assertEquals(1, go.sets.size)
        val other = half.resume(withCamera = true, to = "curl").cameraReady()
        assertEquals("curl", other.item!!.id)
        assertEquals("curl", half.resume(withCamera = true, to = "curl").withoutCamera().item!!.id)
        val video = half.resume(withCamera = false)
        assertEquals(Phase.REST, video.phase)
        assertFalse(video.camera)
        assertFalse(video.paused)
    }

    @Test fun movingToTheCoachKeepsFinishedSets() {
        var r = Run(w).begin(false).next().next().next().ticks(20).finishSet(8, Source.MANUAL)
        val saved = Run.of(Json.map(Json.write(r.toMap())))!!
        r = saved.jumpTo("curl")
        assertEquals("curl", r.item!!.id)
        assertEquals(1, r.sets.size)
        r = r.copy(phase = Phase.WORK, clock = 20).finishSet(10, Source.CAMERA)
        r = r.copy(clock = 1).tick()
        assertEquals("goes back to the unfinished squat set", "squat", r.item!!.id)
        assertEquals(2, r.set)
    }

    @Test fun pausingStopsTheClock() {
        val r = Run(w).begin(false).pause(true)
        assertEquals(r, r.ticks(50))
    }

    @Test fun impossibleManualRepsAreRefused() {
        val e = Catalog.need("squat")
        assertNotNull(Proof.manualProblem(e, 12, 2))
        assertNotNull(Proof.manualProblem(e, 500, 900))
        assertNotNull(Proof.manualProblem(e, 0, 90))
        assertNull(Proof.manualProblem(e, 12, 30))
    }

    @Test fun halfAWorkoutIsNotComplete() {
        val r = Run(
            w
        ).copy(sets = listOf(SetLog("squat", 1, 8, 8, Source.CAMERA, 30), SetLog("squat", 2, 8, 8, Source.CAMERA, 30)))
        assertFalse(r.complete)
        assertFalse(
            r.copy(
                sets = r.sets + listOf(
                    SetLog("plank", 1, 20, 2, Source.TIMER, 2),
                    SetLog("curl", 1, 10, 1, Source.MANUAL, 9)
                )
            ).complete
        )
    }

    @Test fun theCoachSpeaksThreeLanguages() {
        for (l in Lang.values()) {
            val c = Coach(l, "Bhargav")
            for (s in Say.values()) {
                val t = c.line(s, "squat", 2, 10)
                assertTrue("$l $s", t.isNotBlank() && '{' !in t)
            }
        }
        val c = Coach(Lang.EN, "")
        assertEquals("Good morning. Ready for today's workout?", c.hello(8))
        for (q in Cue.values()) Say.of(q)
        for (q in Setup.values()) Say.of(q)
    }
}
