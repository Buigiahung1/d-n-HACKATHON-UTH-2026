package com.uth.smsguard

import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class SessionBoundaryTest {
    @Test fun deletionOnlyAffectsCurrentAccount() {
        val first=UUID.randomUUID().toString()
        val second=UUID.randomUUID().toString()
        assertFalse(accounts.deleteCurrent())
        assertTrue(accounts.submit("alpha",first,true))
        assertTrue(accounts.logout())
        assertTrue(accounts.submit("beta",second,true))
        assertTrue(accounts.deleteCurrent())
        assertFalse(accounts.active())
        assertFalse(accounts.submit("beta",second,false))
        assertTrue(accounts.submit("alpha",first,false))
    }
    private val records = mutableMapOf<String, String>()
    private val accounts = Accounts(records::get) { changes ->
        changes.forEach { (key, value) ->
            if (value == null) records.remove(key) else records[key] = value
        }
        true
    }

    @Test fun noSessionForMissingAccountOrRoleLabel() {
        for (value in listOf("admin", "judge", "id:missing")) {
            records["session"] = value
            assertFalse(accounts.active())
        }
    }

    @Test fun aliasesIgnoreCaseButCredentialsStaySeparate() {
        val first = UUID.randomUUID().toString()
        val second = UUID.randomUUID().toString()
        assertTrue(accounts.submit("First", first, true))
        assertTrue(accounts.logout())
        assertFalse(accounts.submit("FIRST", second, true))
        assertTrue(accounts.submit("Second", second, true))
        assertTrue(accounts.logout())
        assertFalse(accounts.submit("first", second, false))
        assertFalse(accounts.active())
        assertTrue(accounts.submit("FIRST", first, false))
    }

    @Test fun invalidInputDoesNotCreateRecords() {
        val password = UUID.randomUUID().toString()
        for (alias in listOf("ab", "x".repeat(33), "two words", "a@b")) {
            assertFalse(accounts.submit(alias, password, true))
        }
        for (invalid in listOf(" ".repeat(8), "x".repeat(129))) {
            assertFalse(accounts.submit("tester", invalid, true))
        }
        assertTrue(records.isEmpty())
    }
    @Test fun damagedRecordCannotOpenSession() {
        val alias="id:"+java.util.Base64.getEncoder().encodeToString(ByteArray(32))
        records["session"]=alias
        records[alias]="not-a-password-record"
        assertFalse(accounts.active())
    }

    @Test fun failedPersistenceDoesNotLeaveSessionInMemory() {
        val broken=Accounts(records::get) { changes ->
            changes.forEach { (k,v) -> if(v==null) records.remove(k) else records[k]=v }
            false
        }
        assertFalse(broken.submit("local", UUID.randomUUID().toString(),true))
        assertFalse(broken.active())
        assertTrue(records.isEmpty())
    }
}
