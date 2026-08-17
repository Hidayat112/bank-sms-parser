package com.banksmsparser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankSmsParserTest {
  private val parser = BankSmsParser()

  @Test
  fun `all visible samples follow the documented conservative decisions`() {
    val results = parser.parse(VISIBLE_SAMPLES)
    val includedIds = results.mapIndexedNotNull { index, result ->
      if (result.decision == Decision.INCLUDE) index + 1 else null
    }

    assertEquals(listOf(2, 5, 7, 8, 9, 21, 22), includedIds)
    assertEquals(25, results.size)
    assertEquals(18, results.count { it.decision == Decision.EXCLUDE })
  }

  @Test
  fun `parses a clear credit card spend`() {
    val result = parser.parseOne(
      "INR 3,499.00 spent on Kotak Mahindra Bank Credit Card XX4321 at DECATHLON on 16-05-2026.",
    )

    assertEquals(Decision.INCLUDE, result.decision)
    assertEquals(3499.0, result.transaction?.amount ?: 0.0, 0.001)
    assertEquals("INR", result.transaction?.currency)
    assertEquals("Kotak Mahindra Bank", result.transaction?.bank)
    assertEquals("4321", result.transaction?.cardLastFour)
    assertEquals(TransactionType.DEBIT, result.transaction?.type)
  }

  @Test
  fun `excludes debit card before generic card inclusion`() {
    val result = parser.parseOne(
      "Rs 700 debited from your ICICI Bank Debit Card ending 7788 at CAFE on 16-05-26.",
    )

    assertEquals(Decision.EXCLUDE, result.decision)
    assertEquals(ExcludeReason.DEBIT_CARD, result.excludeReason)
  }

  @Test
  fun `excludes OTP`() {
    val result = parser.parseOne("Use 843219 as OTP for your Axis Bank Credit Card transaction.")

    assertEquals(Decision.EXCLUDE, result.decision)
    assertEquals(ExcludeReason.OTP, result.excludeReason)
  }

  @Test
  fun `excludes UPI account debit`() {
    val result = parser.parseOne("INR 90 debited from A/c XX7788 via UPI to tea@okbank.")

    assertEquals(Decision.EXCLUDE, result.decision)
    assertEquals(ExcludeReason.UPI_BANK_ACCOUNT, result.excludeReason)
  }

  @Test
  fun `resolves fintech product to issuer bank`() {
    val result = parser.parseOne(
      "Rs 1,836 spent at HOTEL on your Edge Federal Bank Credit Card ending 4422 on 07-04-2026 via Jupiter.",
    )

    assertEquals(Decision.INCLUDE, result.decision)
    assertEquals("Federal Bank", result.transaction?.bank)
  }

  @Test
  fun `includes card refund as refund`() {
    val result = parser.parseOne(
      "Refund of Rs 450 credited to your HDFC Card XX5678 from BIGBASKET on 12-04-26.",
    )

    assertEquals(Decision.INCLUDE, result.decision)
    assertEquals(TransactionType.REFUND, result.transaction?.type)
  }

  @Test
  fun `keeps foreign transaction currency`() {
    val result = parser.parseOne(
      "EUR 15.50 spent on your HSBC Credit Card XX2468 at MUSEUM on 17-APR-26.",
    )

    assertEquals(Decision.INCLUDE, result.decision)
    assertEquals("EUR", result.transaction?.currency)
    assertEquals(15.5, result.transaction?.amount ?: 0.0, 0.001)
  }

  @Test
  fun `malformed amount fails safely`() {
    val result = parser.parseOne("Spent Rs. 2,4")

    assertEquals(Decision.EXCLUDE, result.decision)
    assertEquals(ExcludeReason.MALFORMED_SMS, result.excludeReason)
    assertNull(result.transaction)
    assertEquals(0.1, result.confidence, 0.001)
  }

  @Test
  fun `support footer cannot turn account transfer into card spend`() {
    val result = parser.parseOne(VISIBLE_SAMPLES.first())

    assertEquals(Decision.EXCLUDE, result.decision)
    assertEquals(ExcludeReason.SAVINGS_ACCOUNT, result.excludeReason)
  }

  @Test
  fun `generic card template is included with reduced confidence`() {
    val result = parser.parseOne(
      "USD 12.99 spent on your Axis Bank Card XX9876 at STREAMING.COM on 13-APR-26.",
    )

    assertEquals(Decision.INCLUDE, result.decision)
    assertTrue(result.confidence in 0.6..0.8)
  }

  @Test
  fun `unknown generic card fails closed`() {
    val result = parser.parseOne("INR 499 spent using Card XX9876 at UNKNOWN SHOP on 13-04-26.")

    assertEquals(Decision.EXCLUDE, result.decision)
    assertEquals(ExcludeReason.UNSUPPORTED_INSTRUMENT, result.excludeReason)
  }

  companion object {
    private val VISIBLE_SAMPLES =
      listOf(
        "Sent Rs.450.00 From HDFC Bank A/C *4521 To BIGBASKET on 02/04/26. Ref 405617287211. Not You? Call 18002586161/SMS BLOCK CC to 7308080808 to block CC.",
        "INR 1,250.00 spent on HDFC Bank Credit Card xx5678 at SWIGGY on 03-04-2026. Avl Limit: INR 1,45,300.00.",
        "ICICI Bank Acct XX123 debited Rs 2,500.00 on 04-Apr-26 & credited to UPI/swiggy@hdfc/Payment. UPI Ref:240412345678. Call 18002662 if not you.",
        "Dear Customer, Rs 50000 credited to your A/c XX4521 on 05-04-2026 by SALARY-ACMECORP. Avl Bal: Rs 1,52,300.45.",
        "INR 320.00 spent using Axis Bank Card no. XX9876 on 06-APR-26 at AMAZON. Available Limit: INR 87,500.00.",
        "Transaction Alert: Rs. 500.00 debited from your HDFC Bank Debit Card ending 1234 at SWIGGY on 06-04-26.",
        "Spent Rs. 1200.00 on YES BANK Credit Card XX8888 at AMAZON on 07-04-26.",
        "Hey there, you've spent Rs 1836.00 to HOSPITALITY PVT DELHI IN on your Edge Federal Bank Credit Card ending 4422 on 07-04-2026. Tap to view your transactions in the Jupiter app.",
        "You've spent Rs. 849.00 at Blackwater Coffee, Gurgaon with your BOBCARD One Credit Card ending in XX9907 on 08-04-2026.",
        "Use 458219 as your OTP for HDFC Bank Net Banking login. Valid for 5 mins.",
        "Avl Bal in your A/C XX4521 as on 08-04-26 is INR 1,02,450.30.",
        "Your HDFC Bank Credit Card xx5678 bill of Rs 23,450.00 is due on 15-04-26.",
        "Get flat 50% off + extra 10% cashback on travel bookings with HDFC Credit Cards this weekend.",
        "Dear Customer, Rs 2,500 will be auto debited via E-Mandate from your HDFC Card XX5678 on 12-04-26.",
        "Transaction Declined: Attempt to spend Rs. 9,999 on your ICICI Credit Card XX1122 at FOREIGN MERCHANT was declined.",
        "Your SIP of Rs 5,000 in Mirae Asset Large Cap Fund folio 12345678 has been debited from A/c XX4521.",
        "Your Rs 75,000.00 spend on HDFC Card xx5678 at CROMA-ELECTRONICS has been converted to EMI of Rs 6,847/month for 12 months at 13% interest.",
        "Finance charge of Rs 1,250.45 + GST Rs 225.08 has been debited from your HDFC Credit Card xx5678 for late payment on bill dated 31-03-2026.",
        "Payment of Rs 23,450.00 received towards your HDFC Bank Credit Card xx5678 on 11-04-26. Thank you.",
        "Rs 1,200 debited from A/c XX4521 via UPI on 11-04-26. UPI/P2A/MOHAN-SHARMA@OKAXIS/Personal. UPI Ref: 240411887211.",
        "Refund of Rs 450.00 has been credited to your HDFC Card xx5678 from BIGBASKET on 12-04-26 against original txn dated 02-04-26.",
        "USD 49.99 spent on your Axis Bank Card XX9876 at NETFLIX.COM/US on 13-APR-26. Foreign currency markup of 3.5% will be applied. INR equivalent will appear in statement.",
        "Premium of Rs 12,500 debited from A/c XX4521 on 13-04-26 for HDFC Life Insurance Policy XYZ-2026. Renewal complete.",
        "Rs.99 debited from A/c XX4521 via UPI on 14-04-26. UPI Ref: 240478234511 to NETFLIX-MONTHLY. Avl Bal: Rs 1,02,351.30.",
        "Spent Rs. 2,4",
      )
  }
}
