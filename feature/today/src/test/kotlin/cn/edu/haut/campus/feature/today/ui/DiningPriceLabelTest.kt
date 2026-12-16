package cn.edu.haut.campus.feature.today.ui

import cn.edu.haut.campus.core.domain.CanteenDishReview
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class DiningPriceLabelTest {
    @Test
    fun personalStarsCannotMakeSamplePriceLookCurrent() {
        val review = CanteenDishReview("item", "hall", "样例菜品", stars = 4,
            updatedAtEpochMs = Instant.parse("2026-12-05T17:30:00Z").toEpochMilli())
        assertEquals("¥8 · 内置参考价，日期未知", diningPriceLabel(8, review))
        assertEquals("¥8 · 本人记录 2026-12-06", diningPriceLabel(8, review.copy(priceYuan = 8)))
    }
}
