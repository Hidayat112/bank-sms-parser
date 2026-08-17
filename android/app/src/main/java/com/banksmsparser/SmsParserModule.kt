package com.banksmsparser

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.bridge.ReadableType
import com.facebook.react.bridge.WritableArray
import com.facebook.react.bridge.WritableMap
import java.util.concurrent.Executors

class SmsParserModule(
  reactContext: ReactApplicationContext,
) : ReactContextBaseJavaModule(reactContext) {
  private val parser by lazy {
    BankSmsParser(AndroidParserConfigLoader.load(reactApplicationContext))
  }
  private val parserExecutor = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "BankSmsParser").apply { isDaemon = true }
  }

  override fun getName(): String = NAME

  @ReactMethod
  fun parseSms(messages: ReadableArray, promise: Promise) {
    val input =
      try {
        List(messages.size()) { index ->
          if (messages.getType(index) != ReadableType.String) {
            throw IllegalArgumentException("messages[$index] must be a string")
          }
          messages.getString(index)
            ?: throw IllegalArgumentException("messages[$index] must not be null")
        }
      } catch (error: Exception) {
        promise.reject("E_INVALID_ARGUMENT", error.message, error)
        return
      }

    parserExecutor.execute {
      try {
        promise.resolve(toWritableArray(parser.parse(input)))
      } catch (error: Exception) {
        promise.reject("E_PARSE_FAILED", "Unable to parse SMS messages", error)
      }
    }
  }

  override fun invalidate() {
    parserExecutor.shutdownNow()
    super.invalidate()
  }

  private fun toWritableArray(results: List<ParsedResult>): WritableArray =
    Arguments.createArray().also { array ->
      results.forEach { array.pushMap(it.toWritableMap()) }
    }

  private fun ParsedResult.toWritableMap(): WritableMap =
    Arguments.createMap().also { map ->
      map.putString("rawSms", rawSms)
      map.putString("decision", decision.name)
      if (excludeReason == null) map.putNull("excludeReason")
      else map.putString("excludeReason", excludeReason.name)
      if (transaction == null) map.putNull("transaction")
      else map.putMap("transaction", transaction.toWritableMap())
      map.putDouble("confidence", confidence)
    }

  private fun Transaction.toWritableMap(): WritableMap =
    Arguments.createMap().also { map ->
      map.putDouble("amount", amount)
      map.putString("currency", currency)
      map.putString("bank", bank)
      if (cardLastFour == null) map.putNull("cardLastFour")
      else map.putString("cardLastFour", cardLastFour)
      if (merchant == null) map.putNull("merchant")
      else map.putString("merchant", merchant)
      map.putString("type", type.name)
      if (date == null) map.putNull("date")
      else map.putString("date", date)
    }

  companion object {
    const val NAME = "SmsParser"
  }
}
