package kz.example.splitbill.work

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

class WorkSchedulerTest {
    private fun at(hour: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 10, hour, 0) }

    @Test fun firstReminderIsPlannedForTheNextEvening() {
        assertEquals(TimeUnit.HOURS.toMillis(9), WorkScheduler.millisUntilEvening(at(10)))
        assertEquals(TimeUnit.HOURS.toMillis(24), WorkScheduler.millisUntilEvening(at(19)))
        assertEquals(TimeUnit.HOURS.toMillis(20), WorkScheduler.millisUntilEvening(at(23)))
    }
}
