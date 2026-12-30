package com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.util

import com.github.hechtcarmel.jetbrainsdebuggermcpplugin.tools.AbstractMcpTool.Companion.integerProperty
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder

/** A slice of this call's snapshot. An omitted limit preserves the original unbounded result. */
internal class ResultPage(arguments: JsonObject) {
    private val offset = ToolArguments.optionalInt(arguments, "offset", 0, min = 0)
    private val limit = ToolArguments.optionalIntOrNull(arguments, "limit", min = 1, max = MAX_PAGE)

    fun <T> select(items: List<T>): List<T> {
        val start = offset.coerceAtMost(items.size)
        val count = (limit ?: items.size).coerceAtMost(items.size - start)
        return items.subList(start, start + count)
    }

    companion object {
        private const val MAX_PAGE = 500

        fun JsonObjectBuilder.pageProperties() {
            put("offset", integerProperty("Matches to skip.", default = 0, minimum = 0))
            put("limit", integerProperty("Page size. Omit for all.", minimum = 1, maximum = MAX_PAGE))
        }
    }
}
