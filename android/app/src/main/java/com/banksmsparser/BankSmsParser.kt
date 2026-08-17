package com.banksmsparser

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.round

/**
 * Pure Kotlin/JVM SMS parser. It deliberately has no Android or React Native dependencies.
 *
 * A result is emitted for every input, in the same order as the input.
 */
class BankSmsParser(
  private val config: ParserConfig = ParserConfig.DEFAULT,
) {
  fun parse(messages: List<String>): List<ParsedResult> = messages.map(::parseOne)

  fun parseOne(rawSms: String): ParsedResult {
    val normalized = normalize(rawSms)
    if (normalized.isBlank()) {
      return excluded(rawSms, ExcludeReason.MALFORMED_SMS, 0.1)
    }

    if (hasMalformedAmount(normalized)) {
      return excluded(rawSms, ExcludeReason.MALFORMED_SMS, 0.1)
    }

    findExclusion(normalized)?.let { reason ->
      return excluded(rawSms, reason, if (reason == ExcludeReason.MALFORMED_SMS) 0.1 else 0.99)
    }

    val eventText = withoutAdvisorySuffix(normalized)
    val eventType =
      detectType(eventText)
        ?: return excluded(rawSms, ExcludeReason.INCOMPLETE_TRANSACTION, 0.92)

    val issuer = resolveIssuer(eventText)
    val genericCard = GENERIC_CARD_REFERENCE.containsMatchIn(eventText) && issuer != null
    val hasCreditInstrument =
      CREDIT_INSTRUMENT.containsMatchIn(eventText) ||
        config.products.any { product -> product.patterns.any { it.containsMatchIn(eventText) } } ||
        genericCard

    if (!hasCreditInstrument) {
      return excluded(rawSms, ExcludeReason.UNSUPPORTED_INSTRUMENT, 0.94)
    }
    if (issuer == null) {
      return excluded(rawSms, ExcludeReason.LOW_CONFIDENCE, 0.35)
    }

    val money = extractMoney(eventText)
      ?: return excluded(rawSms, ExcludeReason.MALFORMED_SMS, 0.1)
    if (money.amount <= 0.0 || !money.amount.isFinite()) {
      return excluded(rawSms, ExcludeReason.MALFORMED_SMS, 0.1)
    }

    val lastFour = extractLastFour(eventText)
    val merchant = extractMerchant(eventText)
    val date = extractDate(eventText)

    var confidence = if (genericCard && !CREDIT_INSTRUMENT.containsMatchIn(eventText)) 0.72 else 0.94
    if (lastFour == null) confidence -= 0.05
    if (merchant == null && eventType != TransactionType.CREDIT) confidence -= 0.07
    if (date == null) confidence -= 0.02
    confidence = clampConfidence(confidence)

    if (confidence < config.minimumConfidence) {
      return excluded(rawSms, ExcludeReason.LOW_CONFIDENCE, confidence)
    }

    return ParsedResult(
      rawSms = rawSms,
      decision = Decision.INCLUDE,
      excludeReason = null,
      transaction =
        Transaction(
          amount = money.amount,
          currency = money.currency,
          bank = issuer,
          cardLastFour = lastFour,
          merchant = merchant,
          type = eventType,
          date = date,
        ),
      confidence = confidence,
    )
  }

  private fun findExclusion(text: String): ExcludeReason? {
    val precedence =
      listOf(
        ExcludeReason.DECLINED,
        ExcludeReason.FUTURE_AUTO_DEBIT,
        ExcludeReason.OTP,
        ExcludeReason.DEBIT_CARD,
        ExcludeReason.UPI_BANK_ACCOUNT,
        ExcludeReason.SALARY_CREDIT,
        ExcludeReason.INVESTMENT,
        ExcludeReason.INSURANCE,
        ExcludeReason.EMI_CONVERSION,
        ExcludeReason.FEE_OR_CHARGE,
        ExcludeReason.CARD_PAYMENT,
        ExcludeReason.BILL_DUE,
        ExcludeReason.BALANCE_ALERT,
        ExcludeReason.OFFER,
        ExcludeReason.SAVINGS_ACCOUNT,
        ExcludeReason.ATM_WITHDRAWAL,
        ExcludeReason.INCOMPLETE_TRANSACTION,
      )

    return precedence.firstNotNullOfOrNull { reason ->
      config.exclusions
        .firstOrNull { it.reason == reason }
        ?.takeIf { rule -> rule.patterns.any { pattern -> pattern.containsMatchIn(text) } }
        ?.reason
    }
  }

  private fun resolveIssuer(text: String): String? {
    config.products.forEach { product ->
      if (product.patterns.any { it.containsMatchIn(text) }) {
        return product.issuer
      }
    }

    return config.banks
      .sortedByDescending(String::length)
      .firstOrNull { bank ->
        Regex("\\b${Regex.escape(bank)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
      }
      ?.let { bank ->
        when (bank) {
          "SBI" -> "State Bank of India"
          "HDFC" -> "HDFC Bank"
          "BOBCARD" -> "BOBCARD / Bank of Baroda"
          "Yes Bank" -> "YES BANK"
          else -> bank
        }
      }
  }

  private fun extractMoney(text: String): Money? {
    val match = AMOUNT.find(text) ?: return null
    val token = match.groups["amount"]?.value ?: return null
    if (!isValidNumber(token)) return null

    val marker = match.groups["currency"]?.value ?: return null
    val currency =
      config.currencies.firstOrNull { rule ->
        rule.symbols.any { marker.equals(it, ignoreCase = true) }
      }?.code ?: return null

    return Money(token.replace(",", "").toDoubleOrNull() ?: return null, currency)
  }

  private fun extractLastFour(text: String): String? =
    LAST_FOUR.find(text)?.groups?.get("digits")?.value

  private fun extractMerchant(text: String): String? {
    val value = MERCHANT.find(text)?.groups?.get("merchant")?.value ?: return null
    return value
      .trim(' ', '-', ':', ',', '.')
      .takeIf { it.length >= 2 && !it.matches(Regex("\\d+")) }
      ?.take(120)
  }

  private fun extractDate(text: String): String? {
    val token = DATE_TOKEN.find(text)?.value?.trim()?.trimEnd('.', ',') ?: return null
    DATE_FORMATS.forEach { formatter ->
      try {
        return LocalDate.parse(token, formatter).toString()
      } catch (_: DateTimeParseException) {
        // Try the next supported date format.
      }
    }
    return null
  }

  private fun detectType(text: String): TransactionType? =
    when {
      REFUND_EVENT.containsMatchIn(text) -> TransactionType.REFUND
      CREDIT_EVENT.containsMatchIn(text) -> TransactionType.CREDIT
      DEBIT_EVENT.containsMatchIn(text) -> TransactionType.DEBIT
      else -> null
    }

  private fun hasMalformedAmount(text: String): Boolean =
    CURRENCY_NUMBER.findAll(text).any { match ->
      val token = match.groups["amount"]?.value.orEmpty()
      token.contains(',') && !isValidNumber(token)
    }

  private fun isValidNumber(token: String): Boolean =
    token.matches(
      Regex("(?:\\d+|\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})+,\\d{3})(?:\\.\\d{1,2})?"),
    )

  private fun withoutAdvisorySuffix(text: String): String {
    val boundary = ADVISORY_BOUNDARY.find(text)?.range?.first ?: return text
    return text.substring(0, boundary).trim()
  }

  private fun excluded(rawSms: String, reason: ExcludeReason, confidence: Double) =
    ParsedResult(
      rawSms = rawSms,
      decision = Decision.EXCLUDE,
      excludeReason = reason,
      transaction = null,
      confidence = clampConfidence(confidence),
    )

  private fun normalize(raw: String): String =
    raw
      .replace('\u00a0', ' ')
      .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
      .replace(Regex("\\s+"), " ")
      .trim()

  private fun clampConfidence(value: Double): Double =
    round(value.coerceIn(0.0, 1.0) * 100.0) / 100.0

  private data class Money(val amount: Double, val currency: String)

  companion object {
    private val AMOUNT =
      Regex(
        "(?<currency>₹|INR|Rs\\.?|USD|EUR|GBP|AED|SGD|CAD|AUD|JPY|\\$|€|£|¥)\\s*(?<amount>\\d[\\d,]*(?:\\.\\d{1,2})?)",
        RegexOption.IGNORE_CASE,
      )
    private val CURRENCY_NUMBER =
      Regex(
        "(?:₹|INR|Rs\\.?|USD|EUR|GBP|AED|SGD|CAD|AUD|JPY|\\$|€|£|¥)\\s*(?<amount>\\d[\\d,]*(?:\\.\\d+)?)",
        RegexOption.IGNORE_CASE,
      )
    private val DEBIT_EVENT =
      Regex("\\b(?:spent|charged|debited|purchase(?:d)?|paid|used)\\b", RegexOption.IGNORE_CASE)
    private val CREDIT_EVENT =
      Regex("\\b(?:credited|credit received|payment received)\\b", RegexOption.IGNORE_CASE)
    private val REFUND_EVENT =
      Regex("\\b(?:refund(?:ed)?|reversal credited|reversed to)\\b", RegexOption.IGNORE_CASE)
    private val CREDIT_INSTRUMENT =
      Regex("\\bcredit\\s+card\\b", RegexOption.IGNORE_CASE)
    private val GENERIC_CARD_REFERENCE =
      Regex("\\bcard\\b[^\\r\\n]{0,24}(?:x{2,}|\\*+)?\\d{4}\\b", RegexOption.IGNORE_CASE)
    private val LAST_FOUR =
      Regex(
        "\\b(?:card|cc)[^\\r\\n]{0,24}?(?:ending(?:\\s+in)?|no\\.?|number)?\\s*[-:]?\\s*(?:x{2,}|\\*+)?\\s*(?<digits>\\d{4})\\b",
        RegexOption.IGNORE_CASE,
      )
    private val MERCHANT =
      Regex(
        "\\b(?:at|to|from)\\s+(?<merchant>.+?)(?=\\s+(?:on|dated|using|via|with|avl\\.?|available|ref(?:erence)?|txn|transaction id|foreign|forex)\\b|[,.](?:\\s|$)|$)",
        RegexOption.IGNORE_CASE,
      )
    private val ADVISORY_BOUNDARY =
      Regex(
        "(?:\\s*[.;,-]\\s*|\\s+)(?:avl\\.?\\s*(?:bal|lmt|limit)(?:ance)?|available\\s+(?:balance|limit)|foreign\\s+(?:currency\\s+)?markup|forex\\s+markup|exchange\\s+rate|INR\\s+equivalent\\s+will\\s+appear\\s+in\\s+statement|to\\s+block\\s+(?:your\\s+)?(?:card|cc)|if\\s+not\\s+you|tap\\s+to\\s+view)\\b",
        RegexOption.IGNORE_CASE,
      )
    private val DATE_TOKEN =
      Regex(
        "\\b(?:\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{1,2}[- ](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[- ]\\d{2,4})\\b",
        RegexOption.IGNORE_CASE,
      )
    private val DATE_FORMATS =
      listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("d/M/uuuu").withLocale(Locale.ENGLISH),
        reducedYearDateFormatter("d/M/"),
        DateTimeFormatter.ofPattern("d-M-uuuu").withLocale(Locale.ENGLISH),
        reducedYearDateFormatter("d-M-"),
        caseInsensitiveDateFormatter("d-MMM-uuuu"),
        reducedYearDateFormatter("d-MMM-"),
        caseInsensitiveDateFormatter("d MMM uuuu"),
        reducedYearDateFormatter("d MMM "),
      )

    private fun caseInsensitiveDateFormatter(pattern: String): DateTimeFormatter =
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern(pattern)
        .toFormatter(Locale.ENGLISH)

    private fun reducedYearDateFormatter(prefixPattern: String): DateTimeFormatter =
      DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern(prefixPattern)
        .appendValueReduced(ChronoField.YEAR, 2, 2, 2000)
        .toFormatter(Locale.ENGLISH)
  }
}

typealias SmsParserCore = BankSmsParser
