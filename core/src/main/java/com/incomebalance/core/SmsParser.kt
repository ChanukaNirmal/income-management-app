package com.incomebalance.core

import java.util.Locale

data class ParsedSms(
    val isBank: Boolean,
    val type: TransactionType?,
    val amount: Double?,
    val balance: Double?,
    val bank: String,
    val reference: String?,
    /** What the money was for, as written in the message. */
    val description: String? = null
)

object SmsParser {
    private val amountAfterCurrency = Regex("""(?i)(?:LKR|Rs\.?|රු\.?)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val amountBeforeCurrency = Regex("""(?i)([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(?:LKR|Rs\.?|රු)""")
    private val balanceRegex = Regex("""(?i)(?:available\s+balance|balance|bal\.?|ශේෂය)[^0-9]{0,35}(?:LKR|Rs\.?|රු\.?)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val refRegex = Regex("""(?i)(?:ref(?:erence)?|txn|transaction)\s*(?:no\.?|id|:)?\s*([A-Z0-9-]{5,30})""")

    /**
     * Sampath sends "LKR 5,700.00 credited to AC **6620 for october", where everything after
     * "for" says what the money was for.
     */
    private val creditToAccount = Regex("""(?i)(?:credited\s+to|debited\s+from)\s+(?:AC|A/C|ACCOUNT)?\s*\**([0-9]{2,})?\s*(?:via\s+[^,\n]+?)?\s+(for|at|to|by)\s+(.+)""")
    private val debitChannel = Regex("""(?i)\b(?:via|at)\s+""")

    /** Lines that carry no meaning once the amount and the reason are read. */
    private val noiseLines = listOf(
        "TO INQ CALL", "GET PROTECTED", "DO NOT SHARE OTP", "DO NOT SHARE", "HOTLINE",
        "LOCAL BANKING", "AVAILABLE BALANCE", "NOT SHARE"
    )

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
        val looksLikeOtp = isOtpOnly(upper)
        if (looksLikeOtp || bank == null) {
            return ParsedSms(false, null, null, null, bank ?: "Bank", null)
        }
        val amount = extractFirstAmount(body)
        val type = detectType(upper)
        // A bank message with no clear direction is still worth keeping, just not as an entry.
        if (type == null) return ParsedSms(false, null, amount, null, bank, null)
        val balance = balanceRegex.find(body)?.groupValues?.getOrNull(1)?.let { parseNumber(it) }
        val reference = refRegex.find(body)?.groupValues?.getOrNull(1)
        return ParsedSms(true, type, amount, balance, bank, reference, describe(body, type))
    }

    fun looksLikeBank(sender: String, body: String): Boolean {
        val upper = body.uppercase(Locale.ROOT)
        return detectBank(sender.uppercase(Locale.ROOT), upper) != null || genericBankSignal(upper)
    }

    /**
     * A one-time password is a message that hands me a code. Almost every Sampath alert ends with
     * "Get protected -Do not Share OTP", so the word alone must never hide a real transaction.
     */
    private fun isOtpOnly(upper: String): Boolean {
        val mentions = upper.contains("OTP") || upper.contains("ONE TIME PASSWORD") || upper.contains("VERIFICATION CODE")
        if (!mentions) return false
        val handsOverCode = Regex("""(?i)(?:otp|code|password)\D{0,15}\d{4,8}""").containsMatchIn(upper) ||
            Regex("""(?i)\d{4,8}\s*(?:is|as)\s+(?:your|the)\s*(?:otp|code|password)""").containsMatchIn(upper)
        // "Do not share OTP" with no code and no transaction in the message.
        val transaction = detectType(upper) != null
        return handsOverCode && !transaction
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
        "SAMPATH" -> "Sampath Bank"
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

    /**
     * Reads what the money was for: "for october", "via ATM at ICBS CASH SET",
     * "via POS at HUTCHISON TELECOM LANKA 76131020". Bank messages that say none of this still
     * get a usable description from the merchant or the message itself.
     */
    private fun describe(body: String, type: TransactionType): String? {
        body.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            val match = creditToAccount.find(line)
            if (match != null) {
                val keyword = match.groupValues[2].lowercase(Locale.ROOT)
                val tail = cleanup(match.groupValues[3])
                if (tail.isNotBlank()) {
                    return when (keyword) {
                        "for" -> if (type == TransactionType.INCOME) "සඳහා $tail" else "$tail සඳහා"
                        "at", "by" -> if (type == TransactionType.EXPENSE) "$tail හි" else "$tail වෙතින්"
                        else -> tail
                    }
                }
            }
        }
        val channel = debitChannel.find(body)
        if (channel != null) {
            val rest = cleanup(body.substring(body.indexOf(channel.value) + channel.value.length))
            if (rest.isNotBlank()) return if (type == TransactionType.EXPENSE) "$rest හි" else "$rest වෙතින්"
        }
        return null
    }

    /** Trims the trailing junk a bank appends after the useful part of the sentence. */
    private fun cleanup(raw: String): String {
        var text = raw
        noiseLines.forEach { noise ->
            val i = text.uppercase(Locale.ROOT).indexOf(noise)
            if (i > 0) text = text.substring(0, i)
        }
        text = text.split('\n').firstOrNull() ?: text
        return text.trim().trim(',', '.', '-', ' ').replace(Regex("""\s+"""), " ")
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
