package app.pizza.engine

import org.junit.Assert.*
import org.junit.Test

class DiaryInsightsTest {
    private fun row(index: Int, rating: Int, crust: Int = 4, bake: Int = 4, digest: Int = 4,
                    style: String = "napoletana") = DiaryRatedBake(index, style, rating, crust, bake, digest)

    @Test fun noHistoryAndMissingRatingsAreExplicit() {
        assertTrue(diaryInsights(emptyList(), "napoletana").successful.isEmpty())
        val result = diaryInsights(listOf(row(0, 0), row(1, 6), row(2, 3)), "napoletana")
        assertEquals(3, result.totalOfStyle)
        assertEquals(1, result.ratedOfStyle)
        assertTrue(result.successful.isEmpty())
    }

    @Test fun onlySuccessfulBakesOfSelectedStyle() {
        val result = diaryInsights(listOf(row(0, 5, style="teglia"), row(1, 4), row(2, 3), row(3, 5)), "napoletana")
        assertEquals(3, result.totalOfStyle)
        assertEquals(listOf(3, 1), result.successful.map { it.index })
        assertEquals(listOf(0), diaryInsights(listOf(row(0,5,style="teglia")), "teglia").successful.map { it.index })
    }

    @Test fun overallRatingFirstThenCompleteDetailsThenMostRecent() {
        val rows = listOf(row(0, 4, 5,5,5), row(1, 5, 0,5,5), row(2, 5, 4,4,4),
            row(3, 5, 5,5,5), row(4, 5, 5,5,5))
        assertEquals(listOf(3,4,2,1,0), diaryInsights(rows,"napoletana").successful.map { it.index })
        assertNull(rows[1].detailSum)
        assertEquals(15, rows[3].detailSum)
        assertEquals(0, rows.first().index) // no in-place reorder
    }

    @Test fun singleSuccessDoesNotInventAlternatives() {
        assertEquals(1, diaryInsights(listOf(row(0, 4), row(1, 2)), "napoletana").successful.size)
    }
}
