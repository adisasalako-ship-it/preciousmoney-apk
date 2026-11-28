package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

object Formatters {
    private val nairaSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }

    /**
     * Formats integer kobo (minor units) as Naira currency string, e.g., 100000L -> "₦1,000.00".
     */
    fun formatKobo(kobo: Long, hidden: Boolean = false): String {
        if (hidden) return "₦••••••"
        val absNaira = BigDecimal.valueOf(kobo).abs().movePointLeft(2)
        val df = DecimalFormat("#,##0.00", nairaSymbols)
        val prefix = if (kobo < 0L) "-₦" else "₦"
        return "$prefix${df.format(absNaira)}"
    }

    fun formatKoboCompact(kobo: Long): String {
        val absNaira = BigDecimal.valueOf(kobo).abs().movePointLeft(2)
        val df = DecimalFormat("#,##0", nairaSymbols)
        val prefix = if (kobo < 0L) "-₦" else "₦"
        return "$prefix${df.format(absNaira)}"
    }

    /**
     * Parses Naira text input (e.g. "1000", "₦ 1,500.50") into exact integer Kobo using BigDecimal.
     */
    fun parseNairaToKobo(input: String): Long? {
        val cleaned = input.trim()
            .replace(",", "")
            .replace("₦", "")
            .replace(Regex("\\s+"), "")
        if (cleaned.isEmpty()) return null
        return try {
            val amountNaira = BigDecimal(cleaned)
            if (amountNaira <= BigDecimal.ZERO) return null
            amountNaira.movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun todayIsoDate(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(Date(nowMillis))
    }

    fun addDaysIso(isoDate: String, days: Int): String {
        val epoch = parseIsoToEpochDay(isoDate) ?: return isoDate
        val millis = (epoch + days) * 86_400_000L
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    fun daysBetweenInclusive(startIso: String, endIso: String): Int {
        val s = parseIsoToEpochDay(startIso) ?: return 0
        val e = parseIsoToEpochDay(endIso) ?: return 0
        return if (e < s) 0 else (e - s + 1).toInt()
    }

    fun daysRemainingFrom(todayIso: String, closingIso: String): Int {
        val t = parseIsoToEpochDay(todayIso) ?: return 0
        val c = parseIsoToEpochDay(closingIso) ?: return 0
        return max(0, (c - t).toInt())
    }

    fun formatTimestamp(millis: Long): String {
        val sdf = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatShortDate(isoDate: String): String {
        return try {
            val utc = TimeZone.getTimeZone("UTC")
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = utc
            }
            val outFmt = SimpleDateFormat("MMM dd, yyyy", Locale.US).apply {
                timeZone = utc
            }
            val parsed = inFmt.parse(isoDate.trim())
            if (parsed != null) outFmt.format(parsed) else isoDate
        } catch (_: Exception) {
            isoDate
        }
    }

    fun parseIsoToEpochDay(isoDate: String): Long? {
        return try {
            val trimmed = isoDate.trim()
            if (!trimmed.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return null
            val parts = trimmed.split("-")
            val year = parts[0].toInt()
            val month = parts[1].toInt() - 1
            val day = parts[2].toInt()
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                isLenient = false
                clear()
                set(year, month, day, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis / 86_400_000L
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Computes the monthly end-of-month withdrawal window (final 3 calendar days of the month).
     * For example: Nov 28–30, Dec 29–31, Feb 26–28 (or 27–29 on leap years).
     */
    fun endOfMonthWithdrawalWindow(nowMillis: Long = System.currentTimeMillis()): EndOfMonthWindow {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = nowMillis
        }
        val year = cal.get(Calendar.YEAR)
        val monthZeroBased = cal.get(Calendar.MONTH)
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val startDay = (maxDay - 2).coerceAtLeast(1)
        val monthOneBased = monthZeroBased + 1

        val windowStartIso = String.format(Locale.US, "%04d-%02d-%02d", year, monthOneBased, startDay)
        val windowEndIso = String.format(Locale.US, "%04d-%02d-%02d", year, monthOneBased, maxDay)
        val currentMonthKey = String.format(Locale.US, "%04d-%02d", year, monthOneBased)

        val monthShortFmt = SimpleDateFormat("MMM", Locale.US)
        val monthShort = monthShortFmt.format(cal.time)
        val windowLabel = "$monthShort $startDay – $monthShort $maxDay, $year"

        val isEligible = currentDay >= startDay
        val daysUntilWindow = if (isEligible) 0 else (startDay - currentDay)

        return EndOfMonthWindow(
            isEligible = isEligible,
            windowStartIso = windowStartIso,
            windowEndIso = windowEndIso,
            windowLabel = windowLabel,
            daysUntilWindow = daysUntilWindow,
            currentMonthKey = currentMonthKey
        )
    }

    private const val NO_EMAIL_DOMAIN = "@noemail.royalmoney.local"

    /**
     * Strips formatting characters from a phone number while preserving a leading '+' if present.
     */
    fun normalizePhoneForStorage(rawPhone: String): String {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) return ""
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return trimmed
        return if (hasPlus) "+$digits" else digits
    }

    /**
     * Produces lookup candidates so users can sign in with "+2348012345678", "2348012345678", or "08012345678"
     * regardless of which representation was stored originally.
     */
    fun phoneLookupCandidates(rawPhone: String): List<String> {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) return emptyList()
        val normalized = normalizePhoneForStorage(trimmed)
        val digits = trimmed.filter { it.isDigit() }
        val candidates = linkedSetOf<String>()
        candidates += trimmed
        if (normalized.isNotBlank()) candidates += normalized
        if (digits.isNotBlank()) {
            candidates += digits
            candidates += "+$digits"
            if (digits.startsWith("0") && digits.length == 11) {
                val intlDigits = "234${digits.drop(1)}"
                candidates += intlDigits
                candidates += "+$intlDigits"
            } else if (digits.startsWith("234") && digits.length == 13) {
                candidates += "0${digits.drop(3)}"
            }
        }
        return candidates.toList()
    }

    fun isValidPhoneNumber(rawPhone: String): Boolean {
        val digits = rawPhone.filter { it.isDigit() }
        return digits.length in 7..15
    }

    const val MIN_DAILY_CONTRIBUTION_KOBO: Long = 100_000L

    fun isValidDesiredAmountKobo(amountKobo: Long?): Boolean =
        amountKobo != null && amountKobo >= MIN_DAILY_CONTRIBUTION_KOBO

    fun isValidPin(pin: String): Boolean =
        pin.length in 4..6 && pin.all { it.isDigit() }

    fun isValidBankAccountNumber(rawAccountNumber: String): Boolean {
        val clean = rawAccountNumber.trim()
        return clean.length in 6..12 && clean.all { it.isDigit() }
    }

    fun isValidLegacyPassword(password: String): Boolean =
        password.length >= 8 && password.any { it.isUpperCase() } && password.any { it.isDigit() }

    fun isValidOptionalEmail(email: String): Boolean {
        val clean = email.trim().lowercase()
        if (clean.isEmpty()) return true
        if (clean.endsWith(NO_EMAIL_DOMAIN)) return false
        val at = clean.indexOf('@')
        val dot = clean.lastIndexOf('.')
        return at > 0 && dot > at + 1 && dot < clean.length - 1 && !clean.contains(' ')
    }

    fun buildUnprovidedEmailPlaceholder(normalizedPhone: String): String {
        val digits = normalizedPhone.filter { it.isDigit() }.ifBlank {
            System.currentTimeMillis().toString()
        }
        return "phone.$digits$NO_EMAIL_DOMAIN"
    }

    fun isSyntheticNoEmailPlaceholder(email: String?): Boolean =
        email?.trim()?.lowercase()?.endsWith(NO_EMAIL_DOMAIN) == true

    fun displayEmail(email: String?): String? {
        val clean = email?.trim().orEmpty()
        return if (clean.isEmpty() || isSyntheticNoEmailPlaceholder(clean)) null else clean
    }
}

data class EndOfMonthWindow(
    val isEligible: Boolean,
    val windowStartIso: String,
    val windowEndIso: String,
    val windowLabel: String,
    val daysUntilWindow: Int,
    val currentMonthKey: String
)

data class StreakSummary(
    val currentStreak: Int,
    val longestStreak: Int,
    val lastApprovedDate: String?,
    val contributedToday: Boolean
)

object StreakCalculator {
    const val MAX_STREAK_DAYS: Int = 31

    /**
     * Calculates consecutive approved contribution days within a savings cycle,
     * capped at [MAX_STREAK_DAYS] (31 days).
     * - Pending and rejected entries must never be passed here.
     * - Duplicate dates are deduplicated before counting.
     */
    fun calculate(
        approvedDates: List<String>,
        programmeStartDate: String? = null,
        programmeClosingDate: String? = null,
        todayIso: String = Formatters.todayIsoDate()
    ): StreakSummary {
        val startEpoch = programmeStartDate?.let { Formatters.parseIsoToEpochDay(it) }
        val closeEpoch = programmeClosingDate?.let { Formatters.parseIsoToEpochDay(it) }

        val dayEpochs = approvedDates
            .mapNotNull { Formatters.parseIsoToEpochDay(it) }
            .filter { day ->
                (startEpoch == null || day >= startEpoch) &&
                    (closeEpoch == null || day <= closeEpoch)
            }
            .distinct()
            .sorted()

        if (dayEpochs.isEmpty()) {
            return StreakSummary(
                currentStreak = 0,
                longestStreak = 0,
                lastApprovedDate = null,
                contributedToday = false
            )
        }

        val todayEpoch = Formatters.parseIsoToEpochDay(todayIso) ?: dayEpochs.last()
        val contributedToday = dayEpochs.contains(todayEpoch)

        var longest = 1
        var run = 1
        for (i in 1 until dayEpochs.size) {
            if (dayEpochs[i] == dayEpochs[i - 1] + 1L) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }

        val latest = dayEpochs.last()
        val current = if (latest == todayEpoch || latest == todayEpoch - 1L) {
            var streak = 1
            var cursor = dayEpochs.size - 1
            while (cursor > 0 && dayEpochs[cursor] - 1L == dayEpochs[cursor - 1]) {
                streak++
                cursor--
            }
            streak
        } else {
            0
        }

        val lastApprovedIso = run {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.format(Date(latest * 86_400_000L))
        }

        return StreakSummary(
            currentStreak = current.coerceAtMost(MAX_STREAK_DAYS),
            longestStreak = longest.coerceAtMost(MAX_STREAK_DAYS),
            lastApprovedDate = lastApprovedIso,
            contributedToday = contributedToday
        )
    }
}
