package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.*
import org.junit.Assert.*
import org.junit.Test

class ForkAppStackTest {
    @Test fun pagedStackIsOneRowPlusDotsWhenItOverflows() {
        assertEquals(56f, pagedAppStackHeight(40f), 0.001f)
        assertEquals(76f, pagedAppStackHeight(60f), 0.001f)
        assertEquals("more pages add the dots, never another row", 70f, pagedAppStackHeight(40f, paged = true), 0.001f)
    }
}
