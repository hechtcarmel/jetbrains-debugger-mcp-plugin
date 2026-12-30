package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.breakpoint

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.models.BreakpointInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class CompactBreakpointTest {
    private val legacy = Json { encodeDefaults = true }
    private val path = "/work/lib-sources.jar!/com/acme/Service.kt"
    private val first = BreakpointInfo("a", "line", path, 42, condition = "i > 3")
    private val second = BreakpointInfo("b", "line", path, 97, enabled = false,
        suspendPolicy = "none", temporary = true, logMessage = "i")

    @Test
    fun sharedFileIsLosslessAndOptIn() {
        val full = BreakpointListResult(listOf(first, second), 2, 1)
        val brief = full.compact()
        assertEquals(path, brief.sharedFile)
        assertTrue(brief.breakpoints.all { it.file == null })
        assertEquals(full.breakpoints, brief.breakpoints.map { it.copy(file = brief.sharedFile) })
        assertFalse("sharedFile" in legacy.encodeToJsonElement(full).jsonObject)
    }

    @Test
    fun noInheritanceForMixedPathsOrMissingFiles() {
        val exception = BreakpointInfo("ex", "exception", exceptionClass = "MyError")
        for (page in listOf(emptyList(), listOf(first), listOf(first, second.copy(file = "/other/Service.kt")),
            listOf(first, exception), listOf(exception, first))) {
            val result = BreakpointListResult(page, page.size, page.count { it.enabled })
            assertSame(result, result.compact())
        }
    }
}
