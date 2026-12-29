package com.example.domain.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object KenyaFormatters {
    private val integerFormat = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))
    private val decimalFormat = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    private val kenyanPhoneRegex = Regex("^(?:\\+254|254|0)(?:7\\d{8}|1\\d{8})$")

    fun formatWholeKsh(amount: Int): String = integerFormat.format(amount)

    fun formatWholeKsh(amount: Long): String = integerFormat.format(amount)

    fun formatQuantity(quantity: Double): String = decimalFormat.format(quantity)

    fun isValidKenyanPhone(input: String): Boolean {
        val normalized = input.replace("\\s|-".toRegex(), "")
        return kenyanPhoneRegex.matches(normalized)
    }

    fun normalizeKenyanPhoneToE164(input: String): String? {
        val digits = input.replace("\\s|-".toRegex(), "")
        if (!kenyanPhoneRegex.matches(digits)) return null
        return when {
            digits.startsWith("+254") -> digits
            digits.startsWith("254") -> "+$digits"
            digits.startsWith("0") -> "+254${digits.drop(1)}"
            else -> null
        }
    }

    val kenyanCounties: List<String> = listOf(
        "Baringo", "Bomet", "Bungoma", "Busia", "Elgeyo-Marakwet",
        "Embu", "Garissa", "Homa Bay", "Isiolo", "Kajiado",
        "Kakamega", "Kericho", "Kiambu", "Kilifi", "Kirinyaga",
        "Kisii", "Kisumu", "Kitui", "Kwale", "Laikipia",
        "Lamu", "Machakos", "Makueni", "Mandera", "Marsabit",
        "Meru", "Migori", "Mombasa", "Murang'a", "Nairobi",
        "Nakuru", "Nandi", "Narok", "Nyamira", "Nyandarua",
        "Nyeri", "Samburu", "Siaya", "Taita-Taveta", "Tana River",
        "Tharaka-Nithi", "Trans Nzoia", "Turkana", "Uasin Gishu", "Vihiga",
        "Wajir", "West Pokot",
    )
}
