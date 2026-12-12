package com.incomebalance.personal.advice

import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.personal.data.LedgerItem
import com.incomebalance.personal.data.PersonalSnapshot
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

enum class Verdict(val label: String) {
    GOOD("හොඳයි"),
    WATCH("පරිස්සමෙන්"),
    RISK("අවදානම්")
}

data class AdviceTip(val title: String, val body: String, val tone: Verdict)

/**
 * Turns my confirmed bank balance into plain advice about how much I may spend.
 *
 * The rules follow a simple household budget: keep a rainy-day reserve, judge spending against
 * what I actually earn, and never let the running total of a month exceed that.
 */
data class Advice(
    val balance: Double,
    /** Average confirmed income of the recent months. */
    val monthlyIncome: Double,
    val averageExpense: Double,
    /** Reserve the balance should keep before anything else. */
    val reserve: Double,
    /** How much of this month I may still spend. */
    val suggestedSpend: Double,
    /** What I have already spent this month. */
    val spentThisMonth: Double,
    /** How much of the month is left, 0f..1f. */
    val monthLeft: Float,
    /** Spending cut as a share of income. */
    val savingsRate: Double,
    val verdict: Verdict,
    val headline: String,
    val tips: List<AdviceTip>
) {
    /** Spent per day so far this month. */
    val dailySpend: Double get() = if (spentThisMonth <= 0.0) 0.0 else spentThisMonth / LocalDate.now().dayOfMonth

    /** What is left to spend per remaining day, capped by today's pace so it stays realistic. */
    val perDay: Double
        get() {
            val daysLeft = max(1, LocalDate.now().lengthOfMonth() - LocalDate.now().dayOfMonth + 1)
            val even = suggestedSpend / daysLeft
            return if (dailySpend > 0.0) min(even, max(dailySpend, even * 0.6)) else even
        }
}

object Advisor {
    private const val RESERVE_MONTHS = 1.0

    /** Advice for the current month from my own ledger. */
    fun advise(snapshot: PersonalSnapshot): Advice {
        val today = LocalDate.now()
        val thisMonth = today.toString().take(7)
        val balance = snapshot.bankBalance

        // A month still running gives a misleading average, so only completed months are used.
        val pastMonths = (1..6).map { today.minusMonths(it.toLong()).toString().take(7) }
        fun sumUnder(entries: List<LedgerItem>, mk: String) =
            entries.filter { it.date.take(7) == mk }.sumOf { it.amount }
        val incomeMonths = pastMonths.map { sumUnder(snapshot.confirmedIncomes, it) }.filter { it > 0.0 }
        val expenseMonths = pastMonths.map { sumUnder(snapshot.confirmedExpenses, it) }.filter { it > 0.0 }
        var monthlyIncome = if (incomeMonths.isEmpty()) 0.0 else incomeMonths.average()
        var averageExpense = if (expenseMonths.isEmpty()) 0.0 else expenseMonths.average()
        val spentThisMonth = sumUnder(snapshot.confirmedExpenses, thisMonth)

        // Nothing confirmed yet in earlier months: fall back to what this month already shows.
        if (monthlyIncome <= 0.0) monthlyIncome = sumUnder(snapshot.confirmedIncomes, thisMonth)
        if (averageExpense <= 0.0) averageExpense = spentThisMonth
        val reserved = min(balance, monthlyIncome * RESERVE_MONTHS)
        val free = max(0.0, balance - reserved)

        // What is left in this month's budget while keeping the reserve untouched.
        val budget = if (monthlyIncome > 0.0) max(0.0, monthlyIncome - spentThisMonth) else free
        val suggestedSpend = min(free, budget)

        val savingsRate = if (monthlyIncome > 0.0) (monthlyIncome - averageExpense) / monthlyIncome else 0.0
        val monthLeft = (today.lengthOfMonth() - today.dayOfMonth + 1).toFloat() / today.lengthOfMonth()

        val verdict = when {
            // Without income there is nothing to judge spending against: ask for entries first.
            monthlyIncome <= 0.0 -> Verdict.WATCH
            balance <= 0.0 || savingsRate < 0.0 -> Verdict.RISK
            suggestedSpend <= 0.0 || savingsRate < 0.2 -> Verdict.WATCH
            else -> Verdict.GOOD
        }

        val headline = when {
            monthlyIncome <= 0.0 ->
                "මේ මාසෙට තහවුරු කළ ආදායමක් නැහැ. පළමුව ලැබීම් තහවුරු කරන්න, ඉන්පසු වියදම් කරන්න."
            suggestedSpend <= 0.0 ->
                "මේ මාසෙට වියදම් කිරීමට ඉතිරි මුදලක් නැහැ. අත්‍යවශ්‍ය වියදම් පමණක් කරන්න."
            verdict == Verdict.RISK ->
                "මේ මාසෙ ඔබ ආදායමට වඩා වැඩියෙන් වියදම් කරමින් ඉන්නවා. දැන් වියදම් අඩු කරන්න."
            verdict == Verdict.WATCH ->
                "මේ මාසෙ සුරකින ලාභය අඩුයි. දිනකට ${Money.format(suggestedSpend / max(1, today.lengthOfMonth() - today.dayOfMonth + 1))} පමණ වියදම් කරන්න."
            else ->
                "ඔබ හොඳ තැනක ඉන්නවා. දිනකට ${Money.format(suggestedSpend / max(1, today.lengthOfMonth() - today.dayOfMonth + 1))} පමණ දක්වා වියදම් කළ හැක."
        }

        val tips = mutableListOf<AdviceTip>()
        if (balance <= 0.0) {
            tips += AdviceTip(
                "බැංකු ශේෂය",
                "ඔබගේ තහවුරු කළ බැංකු ශේෂය ${Money.format(balance)} වේ. මුදල් ලැබෙන තෙක් ණයට වියදම් නොකරන්න.",
                Verdict.RISK
            )
        }
        if (monthlyIncome > 0.0) {
            val reservePart = min(balance, reserved)
            tips += AdviceTip(
                "හදිසි අවස්ථා අරමුදල",
                "මාසික ආදායමෙන් එක් මාසයක් (${Money.format(monthlyIncome)}) හදිසි අවස්ථා සඳහා තබා ගැනීම වඩාත් ආරක්ෂිතයි. දැන් ඔබට ඒ සඳහා ${Money.format(reservePart)} ඇත.",
                if (reservePart >= monthlyIncome * 0.99) Verdict.GOOD else Verdict.WATCH
            )
            val burn = if (spentThisMonth > 0.0 && today.dayOfMonth > 0) spentThisMonth / today.dayOfMonth * today.lengthOfMonth() else averageExpense
            if (burn > monthlyIncome) {
                tips += AdviceTip(
                    "මාසික පිරිවැය",
                    "දැන් ගමන් කරන වේගයට අනුව මේ මාසෙ ${Money.format(burn)} වියදම් විය හැක. එය මාසික ආදායමට වඩා ${Money.format(burn - monthlyIncome)} වැඩියි.",
                    Verdict.RISK
                )
            }
            val target = monthlyIncome * 0.2
            tips += AdviceTip(
                "ඉතිරි කිරීම",
                if (savingsRate >= 0.2)
                    "මාසික ආදායමෙන් ${(savingsRate * 100).toInt()}% ක් ඉතිරි කරනවා. මාසිකව අවම ${Money.format(target)} (20%) ඉතිරි කිරීම ඉලක්කයක් කරගන්න."
                else
                    "මාසිකව අවම ආදායමෙන් 20% (${Money.format(target)}) ඉතිරි කිරීම ඉලක්කයක් කරගන්න. දැන් ඔබ ඉතිරි කරන්නේ ${Money.format(max(0.0, monthlyIncome - averageExpense))} පමණයි.",
                if (savingsRate >= 0.2) Verdict.GOOD else Verdict.WATCH
            )
            tips += AdviceTip(
                "වියදම් සැලසුම (70/20/10)",
                "ආදායමෙන් 70% (${Money.format(monthlyIncome * 0.7)}) අවශ්‍ය වියදම්, 20% (${Money.format(monthlyIncome * 0.2)}) ඉතිරි කිරීම් සහ 10% (${Money.format(monthlyIncome * 0.1)}) අනෙකුත් අවශ්‍යතා සඳහා බෙදන්න.",
                Verdict.GOOD
            )
        } else {
            tips += AdviceTip(
                "ආදායම",
                "ලැබීම් තහවුරු කළ පසු මාසික ආදායම මත පදනම්ව ආරක්ෂිත වියදම් ප්‍රමාණය ගණනය වේ.",
                Verdict.WATCH
            )
        }
        val pendingIncome = snapshot.unconfirmed.filter { it.type == "INCOME" }.sumOf { it.amount }
        if (pendingIncome > 0.0) {
            tips += AdviceTip(
                "තහවුරු කරන්න",
                "${Money.format(pendingIncome)} ක ලැබීම් තහවුරු කිරීමට ඇත. ඒවා දැනට බැංකු ශේෂයට එකතු වී නැත.",
                Verdict.WATCH
            )
        }
        if (monthLeft < 0.4f && suggestedSpend > 0.0) {
            tips += AdviceTip(
                "මාසය අවසානය",
                DateLabels.monthLabel(thisMonth) + " කාලයෙන් ${(100 - monthLeft * 100).toInt()}% ගෙවී ඇත. ඉතිරි ${Money.format(suggestedSpend)} ශේෂය පවත්වා ගැනීමට දිනකට ${Money.format(suggestedSpend / max(1, today.lengthOfMonth() - today.dayOfMonth + 1))} ට වඩා අඩුවෙන් වියදම් කරන්න.",
                Verdict.WATCH
            )
        }

        return Advice(
            balance = balance,
            monthlyIncome = monthlyIncome,
            averageExpense = averageExpense,
            reserve = reserved,
            suggestedSpend = suggestedSpend,
            spentThisMonth = spentThisMonth,
            monthLeft = monthLeft,
            savingsRate = savingsRate,
            verdict = verdict,
            headline = headline,
            tips = tips
        )
    }
}
