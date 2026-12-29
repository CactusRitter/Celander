package com.celander.app.calendar

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LaunchRequestsTest {
    @Test
    fun `a request that comes before the screens are there still brings home to the front, once`() = runTest {
        val launches = LaunchRequests()
        launches.show(ViewRequest(HomeDestination.DAY, null))
        assertNotNull(withTimeoutOrNull(1_000) { launches.arrivals.first() })
        assertNull(withTimeoutOrNull(1_000) { launches.arrivals.first() })
    }
}
