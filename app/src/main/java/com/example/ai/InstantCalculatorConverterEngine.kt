package com.example.ai

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class InstantResult(
  val expression: String,
  val resultText: String,
  val categoryLabel: String,
)

/**
 * Instant Zero-Latency Calculator & Unit/Currency Converter Engine:
 * Evaluates basic math expressions, percentages, GST calculations, and common unit/currency conversions
 * locally in <10ms.
 */
object InstantCalculatorConverterEngine {

  fun evaluateLocally(promptText: String): InstantResult? {
    val clean = promptText.trim()
    val lower = clean.lowercase()

    // 1. Percentage / GST calculation (e.g. "18% of 1250", "calculate 5% gst on 4500", "1250 + 18%")
    val pctMatch = Regex("([\\d.]+)\\s*%\\s*(?:of|on)?\\s*([\\d.]+)", RegexOption.IGNORE_CASE).find(clean)
    if (pctMatch != null) {
      val p = pctMatch.groupValues[1].toDoubleOrNull() ?: return null
      val base = pctMatch.groupValues[2].toDoubleOrNull() ?: return null
      val res = (base * p) / 100.0
      val total = base + res
      val formatted = if (res % 1.0 == 0.0) res.toInt().toString() else String.format(Locale.US, "%.2f", res)
      val totalFmt = if (total % 1.0 == 0.0) total.toInt().toString() else String.format(Locale.US, "%.2f", total)
      return InstantResult(
        expression = clean,
        resultText = "$formatted (Total with base: $totalFmt)",
        categoryLabel = "PERCENTAGE / GST",
      )
    }

    // 2. Unit conversions (km to miles, kg to lbs, celsius to fahrenheit)
    val unitMatch = Regex("([\\d.]+)\\s*(km|kilometer|kilometers|kg|kilogram|kilograms|c|celsius|f|fahrenheit|mi|miles|lb|pounds)\\s*(?:to|in)?\\s*(km|kilometer|kilometers|kg|kilogram|kilograms|c|celsius|f|fahrenheit|mi|miles|lb|pounds)?", RegexOption.IGNORE_CASE).find(clean)
    if (unitMatch != null) {
      val v = unitMatch.groupValues[1].toDoubleOrNull() ?: return null
      val fromU = unitMatch.groupValues[2].lowercase()
      val toU = unitMatch.groupValues[3].lowercase().ifBlank {
        when {
          fromU.startsWith("km") -> "mi"
          fromU.startsWith("mi") -> "km"
          fromU.startsWith("kg") -> "lb"
          fromU.startsWith("lb") -> "kg"
          fromU.startsWith("c") -> "f"
          else -> "c"
        }
      }

      val converted = when {
        fromU.startsWith("km") && toU.startsWith("mi") -> v * 0.621371
        fromU.startsWith("mi") && toU.startsWith("km") -> v / 0.621371
        fromU.startsWith("kg") && toU.startsWith("lb") -> v * 2.20462
        fromU.startsWith("lb") && toU.startsWith("kg") -> v / 2.20462
        (fromU == "c" || fromU.startsWith("celsius")) -> (v * 9.0 / 5.0) + 32.0
        (fromU == "f" || fromU.startsWith("fahrenheit")) -> (v - 32.0) * 5.0 / 9.0
        else -> null
      }

      if (converted != null) {
        val fmtd = String.format(Locale.US, "%.2f", converted)
        return InstantResult(
          expression = clean,
          resultText = "$fmtd ${toU.uppercase()}",
          categoryLabel = "UNIT CONVERSION",
        )
      }
    }

    // 3. Basic arithmetic expression ("124 * 45", "1024 / 8", "45 + 56 - 12")
    if (Regex("^[\\d\\s+\\-*/().]+$").matches(clean) && clean.any { it in "+-*/" }) {
      val calculated = evaluateSimpleArithmetic(clean)
      if (calculated != null) {
        val resStr = if (calculated % 1.0 == 0.0) calculated.toInt().toString() else String.format(Locale.US, "%.4f", calculated)
        return InstantResult(
          expression = clean,
          resultText = resStr,
          categoryLabel = "CALCULATOR",
        )
      }
    }

    return null
  }

  private fun evaluateSimpleArithmetic(expr: String): Double? {
    return runCatching {
      val sanitized = expr.replace("\\s+".toRegex(), "")
      val result = object {
        var pos = -1
        var ch = ' '

        fun nextChar() {
          pos++
          ch = if (pos < sanitized.length) sanitized[pos] else (-1).toChar()
        }

        fun eat(charToEat: Char): Boolean {
          while (ch == ' ') nextChar()
          if (ch == charToEat) {
            nextChar()
            return true
          }
          return false
        }

        fun parse(): Double {
          nextChar()
          val x = parseExpression()
          if (pos < sanitized.length) throw RuntimeException("Unexpected: " + ch)
          return x
        }

        fun parseExpression(): Double {
          var x = parseTerm()
          while (true) {
            when {
              eat('+') -> x += parseTerm()
              eat('-') -> x -= parseTerm()
              else -> return x
            }
          }
        }

        fun parseTerm(): Double {
          var x = parseFactor()
          while (true) {
            when {
              eat('*') -> x *= parseFactor()
              eat('/') -> {
                val denom = parseFactor()
                if (denom == 0.0) throw RuntimeException("Division by zero")
                x /= denom
              }
              else -> return x
            }
          }
        }

        fun parseFactor(): Double {
          if (eat('+')) return parseFactor()
          if (eat('-')) return -parseFactor()
          var x: Double
          val startPos = pos
          if (eat('(')) {
            x = parseExpression()
            eat(')')
          } else if ((ch in '0'..'9') || ch == '.') {
            while ((ch in '0'..'9') || ch == '.') nextChar()
            x = sanitized.substring(startPos, pos).toDouble()
          } else {
            throw RuntimeException("Unexpected: " + ch)
          }
          return x
        }
      }.parse()
      result
    }.getOrNull()
  }
}
