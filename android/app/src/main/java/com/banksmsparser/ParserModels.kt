package com.banksmsparser

enum class Decision {
  INCLUDE,
  EXCLUDE,
}

enum class ExcludeReason {
  BALANCE_ALERT,
  BILL_DUE,
  CARD_PAYMENT,
  DEBIT_CARD,
  DECLINED,
  EMI_CONVERSION,
  FEE_OR_CHARGE,
  FUTURE_AUTO_DEBIT,
  INSURANCE,
  INVESTMENT,
  OFFER,
  OTP,
  SALARY_CREDIT,
  SAVINGS_ACCOUNT,
  UPI_BANK_ACCOUNT,
  ATM_WITHDRAWAL,
  INCOMPLETE_TRANSACTION,
  MALFORMED_SMS,
  UNSUPPORTED_INSTRUMENT,
  LOW_CONFIDENCE,
}

enum class TransactionType {
  DEBIT,
  CREDIT,
  REFUND,
}

data class Transaction(
  val amount: Double,
  val currency: String,
  val bank: String,
  val cardLastFour: String?,
  val merchant: String?,
  val type: TransactionType,
  val date: String?,
)

data class ParsedResult(
  val rawSms: String,
  val decision: Decision,
  val excludeReason: ExcludeReason?,
  val transaction: Transaction?,
  val confidence: Double,
) {
  init {
    require(confidence in 0.0..1.0) { "confidence must be between 0 and 1" }
    require((decision == Decision.INCLUDE) == (transaction != null)) {
      "included results require a transaction; excluded results must not contain one"
    }
    require((decision == Decision.EXCLUDE) == (excludeReason != null)) {
      "excluded results require a reason; included results must not contain one"
    }
  }
}

data class BankProduct(
  val issuer: String,
  val patterns: List<Regex>,
)

data class CurrencyRule(
  val code: String,
  val symbols: List<String>,
)

data class ExclusionRule(
  val reason: ExcludeReason,
  val patterns: List<Regex>,
)

data class ParserConfig(
  val banks: List<String>,
  val products: List<BankProduct>,
  val exclusions: List<ExclusionRule>,
  val currencies: List<CurrencyRule>,
  val minimumConfidence: Double = 0.6,
) {
  companion object {
    private fun regex(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    val DEFAULT =
      ParserConfig(
        banks =
          listOf(
            "Axis Bank",
            "HDFC Bank",
            "HDFC",
            "ICICI Bank",
            "State Bank of India",
            "SBI",
            "Kotak Mahindra Bank",
            "IndusInd Bank",
            "Federal Bank",
            "Bank of Baroda",
            "BOBCARD",
            "Yes Bank",
            "RBL Bank",
            "IDFC FIRST Bank",
            "AU Small Finance Bank",
            "American Express",
            "HSBC",
            "Standard Chartered",
            "Citibank",
          ),
        products =
          listOf(
            BankProduct("Federal Bank", listOf(regex("\\bEdge\\s+Federal\\b"), regex("\\bJupiter\\b"))),
            BankProduct("BOBCARD / Bank of Baroda", listOf(regex("\\bBOBCARD\\s+One\\b"))),
          ),
        exclusions =
          listOf(
            ExclusionRule(
              ExcludeReason.DECLINED,
              listOf(regex("\\b(?:declined|failed|unsuccessful)\\b")),
            ),
            ExclusionRule(
              ExcludeReason.FUTURE_AUTO_DEBIT,
              listOf(
                regex("\\bwill\\s+(?:be\\s+)?(?:auto[ -]?)?debited\\b"),
                regex("\\b(?:scheduled|upcoming)\\s+(?:debit|payment)\\b"),
                regex("\\be[ -]?mandate\\b"),
              ),
            ),
            ExclusionRule(
              ExcludeReason.OTP,
              listOf(
                regex("\\bOTP\\b"),
                regex("\\bone[ -]?time password\\b"),
                regex("\\bverification code\\b"),
              ),
            ),
            ExclusionRule(
              ExcludeReason.DEBIT_CARD,
              listOf(regex("\\bdebit\\s+card\\b")),
            ),
            ExclusionRule(
              ExcludeReason.UPI_BANK_ACCOUNT,
              listOf(regex("\\bUPI\\b"), regex("\\bVPA\\b")),
            ),
            ExclusionRule(
              ExcludeReason.SALARY_CREDIT,
              listOf(regex("\\bSALARY\\b")),
            ),
            ExclusionRule(
              ExcludeReason.INVESTMENT,
              listOf(regex("\\b(?:SIP|mutual\\s+fund|folio|investment)\\b")),
            ),
            ExclusionRule(
              ExcludeReason.INSURANCE,
              listOf(regex("\\b(?:insurance|policy\\s+[A-Z0-9-]+|premium\\s+of)\\b")),
            ),
            ExclusionRule(
              ExcludeReason.EMI_CONVERSION,
              listOf(regex("\\bconverted\\s+to\\s+EMI\\b")),
            ),
            ExclusionRule(
              ExcludeReason.FEE_OR_CHARGE,
              listOf(
                regex("\\b(?:finance|late|annual)\\s+charge\\b"),
                regex("\\binterest\\s+charged\\b"),
                regex("\\bGST\\b"),
              ),
            ),
            ExclusionRule(
              ExcludeReason.CARD_PAYMENT,
              listOf(
                regex("\\bpayment\\s+of\\b.{0,40}\\breceived\\s+towards\\b.{0,30}\\bcredit\\s+card\\b"),
                regex("\\bcard\\s+payment\\s+(?:received|successful)\\b"),
              ),
            ),
            ExclusionRule(
              ExcludeReason.BILL_DUE,
              listOf(
                regex("\\b(?:bill|payment|amount|minimum)\\b.{0,40}\\b(?:is\\s+)?due\\b"),
                regex("\\bdue date\\b"),
                regex("\\bstatement generated\\b"),
              ),
            ),
            ExclusionRule(
              ExcludeReason.BALANCE_ALERT,
              listOf(
                regex("^(?:dear\\s+customer,?\\s+)?(?:avl\\.?|available)\\s+bal"),
                regex("\\bavailable\\s+balance\\b"),
              ),
            ),
            ExclusionRule(
              ExcludeReason.OFFER,
              listOf(
                regex("\\b(?:get\\s+(?:flat\\s+)?\\d+%\\s+off|offer|apply now|pre-approved|preapproved|sale)\\b"),
              ),
            ),
            ExclusionRule(
              ExcludeReason.INCOMPLETE_TRANSACTION,
              listOf(regex("\\b(?:pending|processing|initiated)\\b")),
            ),
            ExclusionRule(
              ExcludeReason.ATM_WITHDRAWAL,
              listOf(regex("\\b(?:cash withdrawal|withdrawn|ATM withdrawal)\\b")),
            ),
            ExclusionRule(
              ExcludeReason.SAVINGS_ACCOUNT,
              listOf(
                regex("\\b(?:a/?c|acct|account)\\b.{0,50}\\b(?:debited|credited|transferred|sent)\\b"),
                regex("\\b(?:debited|credited|transferred|sent)\\b.{0,50}\\b(?:from|to)\\s+(?:your\\s+)?(?:a/?c|acct|account)\\b"),
                regex("\\b(?:transferred|sent|received)\\b.{0,80}\\b(?:a/?c|acct|account|IMPS|NEFT|RTGS)\\b"),
              ),
            ),
          ),
        currencies =
          listOf(
            CurrencyRule("INR", listOf("₹", "INR", "Rs.", "Rs")),
            CurrencyRule("USD", listOf("$", "USD")),
            CurrencyRule("EUR", listOf("€", "EUR")),
            CurrencyRule("GBP", listOf("£", "GBP")),
            CurrencyRule("AED", listOf("AED")),
            CurrencyRule("SGD", listOf("SGD")),
            CurrencyRule("CAD", listOf("CAD")),
            CurrencyRule("AUD", listOf("AUD")),
            CurrencyRule("JPY", listOf("JPY", "¥")),
          ),
      )
  }
}
