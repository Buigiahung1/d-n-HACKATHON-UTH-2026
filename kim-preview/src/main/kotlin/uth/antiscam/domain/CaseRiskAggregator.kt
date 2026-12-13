package uth.antiscam.domain

import uth.antiscam.core.model.Risk

object CaseRiskAggregator {
    fun aggregate(risks: Iterable<Risk>): Risk = risks.maxByOrNull(::priority) ?: Risk.INSUFFICIENT

    private fun priority(risk: Risk): Int = when (risk) {
        Risk.HIGH -> 3
        Risk.CAUTION -> 2
        Risk.NO_SIGNAL -> 0
        Risk.INSUFFICIENT -> 1
    }
}
