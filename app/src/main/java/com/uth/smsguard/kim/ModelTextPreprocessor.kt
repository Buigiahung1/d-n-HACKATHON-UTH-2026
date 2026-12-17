package com.uth.smsguard.kim

import java.text.Normalizer
import uth.antiscam.core.model.TextPreprocessor

/** Kotlin port of Hưng's preprocessing spec 1.1.0. */
class ModelTextPreprocessor : TextPreprocessor {
    private val email = Regex("\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b", RegexOption.IGNORE_CASE)
    private val sensitiveUrl = Regex("([?&](?:token|otp|code|auth|authentication|phone|mobile|account|acct|email|password|secret|key|session|sid)[a-z0-9_-]*=)([^&#\\s]+)", RegexOption.IGNORE_CASE)
    private val account = Regex("((?:\\b(?:số|so)\\s*(?:tài khoản|tai khoan|tk)|\\bstk)\\s*(?:là|la|:|=)?\\s*)\\d{8,20}\\b", RegexOption.IGNORE_CASE)
    private val verificationCode = Regex("(\\b(?:mã\\s+xác\\s+nhận|ma\\s+xac\\s+nhan|verification\\s+code|security\\s+code|one[- ]time\\s+password)\\b[^\\n.]{0,80}?\\s)\\d{4,8}\\b", RegexOption.IGNORE_CASE)
    private val otpContext = Regex("(\\b(?:mã|ma)\\s*otp\\b[^\\n.]{0,80}?\\s)\\d{4,8}\\b", RegexOption.IGNORE_CASE)
    private val phone = Regex("(?<!\\d)(?:\\+?84[\\s.\\-]?[35789]\\d{2}[\\s.\\-]?\\d{3}[\\s.\\-]?\\d{3,4}|0[35789]\\d{2}[\\s.\\-]?\\d{3}[\\s.\\-]?\\d{3,4})(?!\\d)")
    private val longNumber = Regex("(?<![\\w])\\d{8,20}(?![\\w])")
    private val otp = Regex("(\\b(?:mã|ma)?\\s*otp\\s*(?:là|la|:|=)?\\s*)\\d{4,8}\\b", RegexOption.IGNORE_CASE)
    private val inlineSpaces = Regex("[ \\t\\f\\x0B]+")

    override fun normalize(text: String): String {
        val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace("\r\n", "\n").replace('\r', '\n')
        return nfc.split('\n').map { inlineSpaces.replace(it, " ").trim() }
            .filter(String::isNotEmpty).joinToString("\n")
    }

    override fun mask(normalizedText: String): String {
        var text = LinkInspector.maskLinks(normalize(normalizedText))
        text = email.replace(text, "[EMAIL]")
        text = sensitiveUrl.replace(text) { "${it.groupValues[1]}[URL_PARAM]" }
        text = account.replace(text) { "${it.groupValues[1]}[BANK_ACC]" }
        text = verificationCode.replace(text) { "${it.groupValues[1]}[OTP]" }
        text = otpContext.replace(text) { "${it.groupValues[1]}[OTP]" }
        text = phone.replace(text, "[PHONE]")
        text = longNumber.replace(text, "[NUMBER]")
        text = otp.replace(text) { "${it.groupValues[1]}[OTP]" }
        return normalize(text)
    }
}
