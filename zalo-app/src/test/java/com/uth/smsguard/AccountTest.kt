package com.uth.smsguard

import org.junit.Assert.*
import org.junit.Test

class AccountTest {
    @Test fun registrationAndSession() {
        val data = mutableMapOf<String,String>()
        fun open() = Accounts(data::get) { changes ->
            changes.forEach { (k,v) -> if(v==null) data.remove(k) else data[k]=v }
            true
        }
        val password = java.util.UUID.randomUUID().toString()
        assertFalse(open().active())
        assertFalse(open().submit("abc", "short", true))
        assertTrue(open().submit("tester", password, true))
        assertTrue(open().active())
        assertFalse(data.toString().contains(password))
        assertTrue(open().logout())
        assertFalse(open().active())
        assertFalse(open().submit("tester", password+"x", true))
        assertFalse(open().submit("tester", password+"x", false))
        assertFalse(open().active())
        assertTrue(open().submit("tester", password, false))
    }
}
