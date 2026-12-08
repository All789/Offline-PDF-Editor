package com.example

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfEngineTest {
  private fun parseRanges(rangeInput: String, totalPages: Int): List<Int> {
    val result = linkedSetOf<Int>()
    val tokens = rangeInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    for (token in tokens) {
      if ("-" in token) {
        val parts = token.split("-").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size == 2) {
          val from = parts[0].coerceIn(1, totalPages)
          val to = parts[1].coerceIn(1, totalPages)
          val step = if (from <= to) 1 else -1
          var cur = from
          while (true) {
            result.add(cur - 1)
            if (cur == to) break
            cur += step
          }
        }
      } else {
        token.toIntOrNull()?.let { p -> if (p in 1..totalPages) result.add(p - 1) }
      }
    }
    return result.toList()
  }

  @Test
  fun parsePageRanges_parsesRangesAndSinglePages() {
    assertEquals(listOf(0, 1, 2, 4, 7, 6), parseRanges("1-3, 5, 8-7", 10))
  }
}
