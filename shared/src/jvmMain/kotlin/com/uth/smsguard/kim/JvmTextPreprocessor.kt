package com.uth.smsguard.kim

import java.text.Normalizer

fun jvmModelTextPreprocessor() = ModelTextPreprocessor {
    Normalizer.normalize(it, Normalizer.Form.NFC)
}
