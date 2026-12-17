package com.uth.smsguard.analysis

import java.text.Normalizer

/** Port of model/scripts/sms_preprocessing.py, spec 1.1.0. */
internal object SmsPreprocessing {
    const val VERSION = "1.1.0"

    private const val WORD = """[\p{L}\p{N}_]"""
    private const val SPACE = """[\p{Z}\u0009-\u000D\u001C-\u001F\u0085]"""
    private const val DIGIT = """\p{Nd}"""
    private const val START = "(?<!$WORD)(?=$WORD)"
    private const val END = "(?<=$WORD)(?!$WORD)"
    private val inlineSpace = Regex("""[ \t\f\x0B]+""")
    private val edgeSpace = Regex("^$SPACE+|$SPACE+\\z")
    private val email = Regex("(?iu)$START[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$END")
    private val sensitiveParam = Regex(
        "(?iu)([?&](?:token|otp|code|auth|authentication|phone|mobile|account|acct|email|password|secret|key|session|sid)[a-z0-9_-]*=)" +
            "((?:(?!$SPACE)[^&#])+)",
    )
    private val account = Regex(
        "(?iu)((?:$START(?:số|so)$SPACE*(?:tài khoản|tai khoan|tk)|${START}stk)$SPACE*(?:là|la|:|=)?$SPACE*)$DIGIT{8,20}$END",
    )
    private val verificationContext = Regex(
        "(?iu)($START(?:mã${SPACE}+xác${SPACE}+nhận|ma${SPACE}+xac${SPACE}+nhan|verification${SPACE}+code|" +
            "security${SPACE}+code|one[- ]time${SPACE}+password)$END[^\n.]{0,80}?$SPACE)$DIGIT{4,8}$END",
    )
    private val otpContext = Regex("(?iu)($START(?:mã|ma)${SPACE}*otp$END[^\n.]{0,80}?$SPACE)$DIGIT{4,8}$END")
    private const val PHONE_SEPARATOR = """[\p{Z}\u0009-\u000D\u001C-\u001F\u0085.\-]?"""
    private val phone = Regex(
        "(?<!$DIGIT)(?:\\+?84$PHONE_SEPARATOR[35789]$DIGIT{2}$PHONE_SEPARATOR$DIGIT{3}$PHONE_SEPARATOR$DIGIT{3,4}" +
            "|0[35789]$DIGIT{2}$PHONE_SEPARATOR$DIGIT{3}$PHONE_SEPARATOR$DIGIT{3,4})(?!$DIGIT)",
    )
    private val identifier = Regex("(?<!$WORD)$DIGIT{8,20}(?!$WORD)")
    private val otp = Regex("(?iu)($START(?:mã|ma)?${SPACE}*otp$SPACE*(?:là|la|:|=)?$SPACE*)$DIGIT{4,8}$END")

    fun preprocess(input: String): String {
        var text = normalize(input)
        text = email.replace(text, "[EMAIL]")
        text = sensitiveParam.replace(text) { it.groupValues[1] + "[URL_PARAM]" }
        text = account.replace(text) { it.groupValues[1] + "[BANK_ACC]" }
        text = verificationContext.replace(text) { it.groupValues[1] + "[OTP]" }
        text = otpContext.replace(text) { it.groupValues[1] + "[OTP]" }
        text = phone.replace(text, "[PHONE]")
        text = identifier.replace(text, "[NUMBER]")
        text = otp.replace(text) { it.groupValues[1] + "[OTP]" }
        return normalize(text)
    }

    private fun normalize(input: String): String = Normalizer.normalize(input, Normalizer.Form.NFC)
        .replace("\r\n", "\n").replace('\r', '\n').lineSequence()
        .map { edgeSpace.replace(inlineSpace.replace(it, " "), "") }
        .filter(String::isNotEmpty)
        .joinToString("\n")
}
