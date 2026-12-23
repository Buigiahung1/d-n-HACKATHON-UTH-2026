package com.uth.smsguard.platform.inbox

import android.content.Context

/** Only aggregate technical events; never store notification fields, names or text. */
internal enum class IngressGate { ACCEPT, OTHER_APP, OTHER_PROFILE, PROTECTION_OFF, ACCESS_MISSING }

internal fun ingressGate(sourcePackage:String, sameProfile:Boolean, protected:Boolean, access:Boolean):IngressGate = when {
    sourcePackage!="com.zing.zalo" -> IngressGate.OTHER_APP
    !sameProfile -> IngressGate.OTHER_PROFILE
    !protected -> IngressGate.PROTECTION_OFF
    !access -> IngressGate.ACCESS_MISSING
    else -> IngressGate.ACCEPT
}

internal object IngressDiagnostics {
    private const val STORE="ingress_diagnostics"
    private val events=listOf("connected","disconnected","callback")+IngressGate.values().map { it.name }
    @Synchronized fun record(context:Context,event:String) {
        if(event !in events)return
        val p=context.getSharedPreferences(STORE,Context.MODE_PRIVATE)
        p.edit().putLong(event,p.getLong(event,0L)+1L).apply()
    }
    fun snapshot(context:Context):Map<String,Long> {
        val p=context.getSharedPreferences(STORE,Context.MODE_PRIVATE)
        return events.associateWith { p.getLong(it,0L) }
    }
}
