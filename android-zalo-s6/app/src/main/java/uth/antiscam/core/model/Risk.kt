package uth.antiscam.core.model


enum class Risk(val code: String) {
    HIGH("high"),
    CAUTION("caution"),
    NO_SIGNAL("no_signal"),
    INSUFFICIENT("insufficient"),
}
