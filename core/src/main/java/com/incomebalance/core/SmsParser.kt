package com.incomebalance.core

import java.util.Locale

data class ParsedSms(
    val isBank: Boolean,
    val type: TransactionType?,
    val amount: Double?,
    val balance: Double?,
    val bank: String,
    val reference: String?
)

object SmsParser {
    private val amountAfterCurrency = Regex("""(?i)(?:LKR|Rs\.?|රු\.?)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val amountBeforeCurrency = Regex("""(?i)([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:LKR|Rs\.?|රු)""")
    private val balanceRegex = Regex("""(?i)(?:available\s+balance|balance|bal\.?|ශේෂය)[^0-9]{0,35}(?:LKR|Rs\.?|රු\.?)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val refRegex = Regex("""(?i)(?:ref(?:erence)?|txn|transaction)\s*(?:no\.?|id|:)?\s*([A-Z0-9-]{5,30})""")

    private val bankTokens = listOf(
        "COMBANK", "COMMERCIAL BANK", "COMMERCIALBK", "BOC", "BANK OF CEYLON",
        "SAMPATH", "HNB", "HATTON", "NDB", "SEYLAN", "PEOPLES", "DFCC", "NATIONS",
        "AMANA", "PANASIA", "PAN ASIA", "UNION BANK", "HSBC", "STANDARD CHARTERED",
        "NTB", "LOLC", "SANASA", "RDB", "CARGILLS", "SDB", "MBSL", "BANK"
    )

    private val debitPhrases = listOf(
        "has been debited", "was debited", "debited", "debit", "withdrawn", "withdrawal",
        "purchase", "paid to", "payment of", "deducted", "spent", "උපුටා", "ගෙව", "වියදම", "අයකර"
    )
    private val creditPhrases = listOf(
        "has been credited", "was credited", "credited to", "credited", "deposited", "deposit",
        "received", "inward remittance", "transfer received", "බැර", "ලැබ", "ආදායම", "ජමා", "පැමිණ"
    )

    fun parse(sender: String, body: String): ParsedSms {
        val upper = body.uppercase(Locale.ROOT)
        val address = sender.uppercase(Locale.ROOT)
        val bank = detectBank(address, upper) ?: if (genericBankSignal(upper)) "Bank" else null
        val looksLikeOtp = upper.contains("OTP") || upper.contains("ONE TIME PASSWORD") || upper.contains("VERIFICATION CODE")
        if (looksLikeOtp || bank == null) {
            return ParsedSms(false, null, null, null, bank ?: "Bank", null)
        }
        val amount = extractFirstAmount(body) ?: return ParsedSms(false, null, null, null, bank, null)
        val type = detectType(upper) ?: return ParsedSms(false, null, amount, null, bank, null)
        val balance = balanceRegex.find(body)?.groupValues?.getOrNull(1)?.let { parseNumber(it) }
        val reference = refRegex.find(body)?.groupValues?.getOrNull(1)
        return ParsedSms(true, type, amount, balance, bank, reference)
    }

    fun looksLikeBank(sender: String, body: String): Boolean {
        val upper = body.uppercase(Locale.ROOT)
        return detectBank(sender.uppercase(Locale.ROOT), upper) != null || genericBankSignal(upper)
    }

    private fun genericBankSignal(upper: String): Boolean {
        val money = upper.contains("LKR") || upper.contains("RS.") || upper.contains("රු")
        val banking = listOf("A/C", "ACCOUNT", "DEBIT", "CREDIT", "BALANCE", "TRANSACTION", "CARD").any { upper.contains(it) }
        return money && banking
    }

    private fun detectBank(address: String, body: String): String? {
        val token = bankTokens.firstOrNull { address.contains(it) }
        if (token != null) return displayName(token)
        if (body.contains("LKR") || body.contains("RS.") || body.contains("රු")) {
            val bodyToken = bankTokens.firstOrNull { body.contains(it) }
            if (bodyToken != null) return displayName(bodyToken)
        }
        return null
    }

    private fun displayName(token: String): String = when (token) {
        "COMBANK", "COMMERCIAL BANK", "COMMERCIALBK" -> "Commercial Bank"
        "BOC", "BANK OF CEYLON" -> "Bank of Ceylon"
        "HNB", "HATTON" -> "Hatton National Bank"
        "NDB" -> "NDB Bank"
        "NTB", "NATIONS", "NATIONS TRUST" -> "Nations Trust Bank"
        "PANASIA", "PAN ASIA" -> "Pan Asia Bank"
        "HSBC" -> "HSBC"
        "STANDARD CHARTERED" -> "Standard Chartered"
        else -> token.lowercase(Locale.ROOT).split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
    }

    private fun detectType(upper: String): TransactionType? {
        val debit = firstPhraseIndex(upper, debitPhrases)
        val credit = firstPhraseIndex(upper, creditPhrases)
        return when {
            debit >= 0 && credit >= 0 -> if (debit < credit) TransactionType.EXPENSE else TransactionType.INCOME
            debit >= 0 -> TransactionType.EXPENSE
            credit >= 0 -> TransactionType.INCOME
            else -> null
        }
    }

    private fun firstPhraseIndex(text: String, phrases: List<String>): Int {
        var best = -1
        phrases.forEach { p ->
            val i = text.indexOf(p.uppercase(Locale.ROOT))
            if (i >= 0 && (best < 0 || i < best)) best = i
        }
        return best
    }

    private fun extractFirstAmount(body: String): Double? {
        val matches = mutableListOf<Pair<Int, Double>>()
        amountAfterCurrency.findAll(body).forEach { m ->
            parseNumber(m.groupValues[1])?.let { matches.add(m.range.first to it) }
        }
        if (matches.isEmpty()) {
            amountBeforeCurrency.findAll(body).forEach { m ->
                parseNumber(m.groupValues[1])?.let { matches.add(m.range.first to it) }
            }
        }
        return matches.minByOrNull { it.first }?.second
    }

    fun parseNumber(raw: String): Double? = raw.replace(",", "").toDoubleOrNull()
}
