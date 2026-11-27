package com.personalbackup.monitor.utils

import android.util.Log

object KeywordAlert {

    private const val TAG = "KeywordAlert"

    private val ALERT_KEYWORDS = listOf(
        "password", "otp", "code", "pin", "bank", "transfer",
        "payment", "account", "login", "verify", "verification",
        "credit card", "debit card", "cvv", "expire",
        "urgent", "emergency", "help me", "danger",
        "police", "hospital", "accident",
        "delete", "hack", "stolen", "lost",
        "money", "loan", "pay", "rupee", "dollar",
        "whatsapp", "facebook", "instagram",
        "location", "address", "where are you"
    )

    fun checkKeywords(text: String): List<String> {
        val lower = text.lowercase()
        return ALERT_KEYWORDS.filter { lower.contains(it) }
    }

    fun hasKeywords(text: String): Boolean {
        val lower = text.lowercase()
        return ALERT_KEYWORDS.any { lower.contains(it) }
    }

    fun buildAlertTag(matchedKeywords: List<String>): String {
        return "KEYWORD ALERT [${matchedKeywords.joinToString(", ")}]"
    }
}
