package com.banksmsparser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Android-only adapter that loads the bundled parser config from app assets.
 */
object AndroidParserConfigLoader {
  fun load(context: Context): ParserConfig {
    val json =
      context.assets.open("parser_config.json").bufferedReader().use { reader ->
        JSONObject(reader.readText())
      }

    require(json.getInt("version") == 1) { "Unsupported parser config version" }

    return ParserConfig(
      banks = json.getJSONArray("banks").strings(),
      products =
        json.getJSONArray("products").objects().map { product ->
          BankProduct(
            issuer = product.getString("issuer"),
            patterns = product.getJSONArray("patterns").strings().map(::compiledRegex),
          )
        },
      exclusions =
        json.getJSONArray("exclusions").objects().map { rule ->
          ExclusionRule(
            reason = ExcludeReason.valueOf(rule.getString("reason")),
            patterns = rule.getJSONArray("patterns").strings().map(::compiledRegex),
          )
        },
      currencies =
        json.getJSONArray("currencies").objects().map { currency ->
          CurrencyRule(
            code = currency.getString("code"),
            symbols = currency.getJSONArray("symbols").strings(),
          )
        },
      minimumConfidence = json.getDouble("minimumConfidence"),
    )
  }

  private fun compiledRegex(pattern: String): Regex =
    Regex(pattern, RegexOption.IGNORE_CASE)

  private fun JSONArray.strings(): List<String> =
    List(length()) { index -> getString(index) }

  private fun JSONArray.objects(): List<JSONObject> =
    List(length()) { index -> getJSONObject(index) }
}
