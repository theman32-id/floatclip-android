package com.floatclip.app.util

object TextDetector {

    private val urlRegex = Regex(
        pattern = """https?://[^\s<>"']+""",
        option = RegexOption.IGNORE_CASE
    )

    // A standalone 4-8 digit run. The lookarounds avoid taking the first
    // eight digits from a longer phone/account number.
    private val otpRegex = Regex("""(?<!\d)(\d{4,8})(?!\d)""")

    private val variableRegex = Regex("""\{\{\s*([A-Za-z0-9_]+)\s*}}""")

    fun firstUrl(text: String): String? {
        return urlRegex.find(text)?.value?.trimEnd('.', ',', ')', ']', '}')
    }

    fun isUrl(text: String): Boolean = firstUrl(text) != null

    fun extractOtp(text: String): String? {
        return otpRegex.find(text)?.groupValues?.getOrNull(1)
    }

    fun variablesIn(text: String): List<String> {
        return variableRegex.findAll(text)
            .map { it.groupValues[1] }
            .distinct()
            .toList()
    }

    fun fillVariables(text: String, values: Map<String, String>): String {
        return variableRegex.replace(text) { match ->
            val name = match.groupValues[1]
            values[name].orEmpty()
        }
    }
}
