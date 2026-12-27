package uk.pixelinteractor.app.profile

import android.content.Context

class KnownDetails(context: Context) {
    private val prefs = context.getSharedPreferences("watson_details", Context.MODE_PRIVATE)

    fun get(key: String): String = prefs.getString(key, "") ?: ""

    fun put(key: String, value: String) {
        prefs.edit().putString(key, value.trim()).apply()
    }

    fun valueForField(label: String): String? {
        val key = FieldMatcher.keyFor(label) ?: return null
        val direct = get(key)
        if (direct.isNotBlank()) return direct
        if (key == "fullName") {
            val joined = listOf(get("firstName"), get("lastName")).filter { it.isNotBlank() }.joinToString(" ")
            if (joined.isNotBlank()) return joined
        }
        if (key == "firstName" || key == "lastName") {
            val full = get("fullName")
            if (full.isNotBlank()) {
                val parts = full.split(" ")
                return if (key == "firstName") parts.first() else parts.drop(1).joinToString(" ").ifBlank { null }
            }
        }
        return null
    }

    fun remember(phrase: String): String {
        val text = phrase.lowercase()
        val pairs = listOf(
            "my name is" to "fullName",
            "my first name is" to "firstName",
            "my last name is" to "lastName",
            "my email is" to "email",
            "my date of birth is" to "dob",
            "my birthday is" to "dob",
            "my phone is" to "phone",
            "my address is" to "address",
            "my city is" to "city",
            "my postcode is" to "postcode"
        )
        for ((prefix, key) in pairs) {
            if (text.startsWith(prefix)) {
                val value = phrase.substring(prefix.length).trim()
                if (value.isBlank()) return "I did not catch the value."
                if (FieldMatcher.isSecret(prefix, false) || FieldMatcher.isSecret(value, false)) {
                    return "I will not store a password or other secret."
                }
                put(key, value)
                return "Saved."
            }
        }
        if (text.contains("password")) return "I will not store a password."
        return "Say remember my name is, then the value. I can also remember email, date of birth, phone, address, city, and postcode. Never a password."
    }
}
