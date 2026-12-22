package com.uth.smsguard.platform.inbox
import org.junit.Test
import org.junit.Assert.*
class LiveCheckTest {
    @Test fun requiresDeliveryAndVisibleConfirmation(){
        val a=LiveCheck(100,200)
        a.record(90,300,"k",1,false,false)
        a.record(101,199,"k",1,false,false)
        assertEquals(0,a.count)
        for(i in 1..3)a.record(100+i.toLong(),200+i.toLong(),"k",i,i==3,i==3)
        assertEquals("SUBMITTED",a.outcome)
        assertNull(a.seenBanner)
        a.confirm(false);a.confirm(true)
        assertEquals(false,a.seenBanner)
        a.record(120,220,"z",2,false,false)
        assertEquals(3,a.count)
    }
    @Test fun cannotConfirmMixingOrHistory(){
        val a=LiveCheck(0,0)
        a.record(1,1,"a",1,false,false)
        a.record(2,2,"b",2,false,false)
        assertEquals("MIXED",a.outcome)
        a.confirm(true);assertNull(a.seenBanner)
        val b=LiveCheck(0,0)
        b.record(0,1,"a",2,false,false)
        assertEquals("HISTORY",b.outcome)
    }
    @Test fun noProofFromUnroutableExpiredOrPremature(){
        for((key,reason) in listOf(null to "SINGLE","e" to "EARLY")){
            val a=LiveCheck(100,100)
            a.record(101,101,key,1,true,true)
            assertEquals(reason,a.outcome)
        }
        val a=LiveCheck(10,100)
        a.record(120010,120010,"k",1,false,false)
        assertEquals("EXPIRED",a.outcome)
    }
    @Test fun missingUrgentAndBlockedAreSeparate(){
        for(alert in listOf(true,false)){
            val a=LiveCheck(0,0)
            for(i in 1..3)a.record(i.toLong(),i.toLong(),"one",i,i==3 && alert,false)
            assertEquals(if(alert)"BLOCKED" else "NO_URGENT",a.outcome)
        }
    }
}
