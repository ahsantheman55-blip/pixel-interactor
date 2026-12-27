package uk.pixelinteractor.app.profile

object FieldMatcher {
    private val passwordWords = listOf(
        "password", "passwd", "passcode", "pin", "secret", "one time", "otp", "cvv", "cvc"
    )

    fun isSecret(label: String, passwordFlag: Boolean): Boolean {
        if (passwordFlag) return true
        val text = label.lowercase()
        return passwordWords.any { text.contains(it) }
    }

    fun keyFor(label: String): String? {
        val text = label.lowercase()
        if (isSecret(text, false)) return null
        return when {
            containsAny(text, "email", "e-mail") -> "email"
            containsAny(text, "first name", "given name", "forename") -> "firstName"
            containsAny(text, "last name", "surname", "family name") -> "lastName"
            containsAny(text, "full name", "your name", "real name") || text.trim() == "name" -> "fullName"
            containsAny(text, "date of birth", "birth date", "birthday", "dob") -> "dob"
            containsAny(text, "phone", "mobile", "telephone", "tel") -> "phone"
            containsAny(text, "postcode", "post code", "zip") -> "postcode"
            containsAny(text, "city", "town") -> "city"
            containsAny(text, "address", "street") -> "address"
            else -> null
        }
    }

    fun isAgreement(label: String): Boolean {
        val text = label.lowercase()
        return containsAny(
            text,
            "terms",
            "conditions",
            "privacy",
            "agreement",
            "i agree",
            "accept the",
            "consent",
            "copyright"
        )
    }

    fun isTermsYesButton(label: String): Boolean {
        val text = label.lowercase().trim()
        if (!isAgreement(text) && !containsAny(text, "agree", "accept", "consent")) return false
        return containsAny(text, "yes", "agree", "accept", "allow", "consent", "ok", "okay")
    }

    fun isSubmitButton(label: String): Boolean {
        val text = label.lowercase()
        if (isTermsYesButton(text) || isAgreement(text)) return false
        return containsAny(text, "submit", "create account", "sign up", "register", "continue", "next", "send")
    }

    private fun containsAny(text: String, vararg needles: String): Boolean {
        return needles.any { text.contains(it) }
    }
}
