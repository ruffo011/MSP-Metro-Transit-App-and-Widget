package com.peter.metrotransit.tracking

import com.peter.metrotransit.data.Departure
import com.peter.metrotransit.data.Favorite
import org.junit.Assert.assertEquals
import org.junit.Test

class EvaluateTest {
    private val t0 = 1_800_000_000L // scheduled departure when tracking started
    private val now = t0 - 10 * 60 // ten minutes before

    private fun trip(mode: AlertMode = AlertMode.ONE_MIN) = TrackedTrip(
        tripId = "123",
        stop = Favorite(id = "", label = "Stop", stopId = 1),
        stopName = "Stop",
        route = "Blue",
        destination = "Downtown",
        baselineTime = t0,
        lastTime = t0,
        lastAlertedTime = t0,
        live = false,
        alertMode = mode,
        startedAt = now,
    )

    private fun dep(time: Long, live: Boolean = true) = Departure(tripId = "123", departureTime = time, actual = live)

    @Test fun unchangedTimeJustUpdates() {
        val (next, outcome) = evaluate(trip(), dep(t0), now)
        assertEquals(Outcome.Update, outcome)
        assertEquals(true, next.live)
    }

    @Test fun subMinuteJitterDoesNotAlert() {
        assertEquals(Outcome.Update, evaluate(trip(), dep(t0 + 45), now).second)
        assertEquals(Outcome.Update, evaluate(trip(), dep(t0 - 30), now).second)
    }

    @Test fun oneMinuteLaterAlerts() {
        val (next, outcome) = evaluate(trip(), dep(t0 + 60), now)
        assertEquals(Outcome.Alert(1), outcome)
        assertEquals(t0 + 60, next.lastAlertedTime)
    }

    @Test fun twoMinutesEarlierAlertsNegative() {
        assertEquals(Outcome.Alert(-2), evaluate(trip(), dep(t0 - 120), now).second)
    }

    @Test fun alertsAreRelativeToLastAlert() {
        val (afterFirst, _) = evaluate(trip(), dep(t0 + 120), now)
        // Moves back by 30 s: not enough to alert again.
        assertEquals(Outcome.Update, evaluate(afterFirst, dep(t0 + 90), now).second)
        // Moves back to the original time: 2 min earlier than last alert.
        assertEquals(Outcome.Alert(-2), evaluate(afterFirst, dep(t0), now).second)
    }

    @Test fun twoMinuteModeIgnoresOneMinute() {
        assertEquals(Outcome.Update, evaluate(trip(AlertMode.TWO_MIN), dep(t0 + 60), now).second)
        assertEquals(Outcome.Alert(2), evaluate(trip(AlertMode.TWO_MIN), dep(t0 + 120), now).second)
    }

    @Test fun earlierOnlyModeIgnoresLater() {
        assertEquals(Outcome.Update, evaluate(trip(AlertMode.EARLIER_ONLY), dep(t0 + 300), now).second)
        assertEquals(Outcome.Alert(-1), evaluate(trip(AlertMode.EARLIER_ONLY), dep(t0 - 60), now).second)
    }

    @Test fun vanishingNearDepartureTimeMeansDeparted() {
        assertEquals(Outcome.Departed, evaluate(trip(), null, t0 - 30).second)
        assertEquals(Outcome.Departed, evaluate(trip(), null, t0 + 300).second)
    }

    @Test fun vanishingEarlyWarnsOnceAfterThreePolls() {
        var t = trip()
        val outcomes = (1..4).map { evaluate(t, null, now).also { t = it.first }.second }
        assertEquals(listOf(Outcome.Update, Outcome.Update, Outcome.MaybeCancelled, Outcome.Update), outcomes)
    }

    @Test fun reappearingResetsMissingCount() {
        val (missingOnce, _) = evaluate(trip(), null, now)
        assertEquals(0, evaluate(missingOnce, dep(t0), now).first.missingPolls)
    }

    @Test fun stillListedLongAfterItsTimeMeansDeparted() {
        assertEquals(Outcome.Departed, evaluate(trip(), dep(t0), t0 + 180).second)
    }
}
