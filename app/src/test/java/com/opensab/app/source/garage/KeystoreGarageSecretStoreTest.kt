package com.opensab.app.source.garage

import com.opensab.sab.session.crypto.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeystoreGarageSecretStoreTest {

    private class FakeKeyValueStore : KeyValueStore {
        private val map = linkedMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String) {
            map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
        override fun keys(): Set<String> = map.keys.toSet()
        override fun clear() = map.clear()
    }

    @Test
    fun bindsTokensByActionIdAndCanonicalOriginWithoutPrefixCollisions() {
        val kv = FakeKeyValueStore()
        kv.putString("garage_token_g1", "legacy-unbound-token")
        val store = KeystoreGarageSecretStore(kv)

        // Legacy unbound key must never be returned on origin-bound reads.
        assertNull(store.getToken("g1", "https://ha.local/hook"))

        store.setToken("g1", "https://ha.local:443/hook", "tok-g1-a")
        store.setToken("g1", "https://other.local/hook", "tok-g1-b")
        store.setToken("g10", "https://ha.local/hook", "tok-g10")

        assertEquals("tok-g1-a", store.getToken("g1", "HTTPS://HA.LOCAL/other-path"))
        assertEquals("tok-g1-b", store.getToken("g1", "https://other.local/other-path"))
        assertNull(store.getToken("g1", "http://ha.local/hook"))

        store.removeToken("g1", "https://ha.local/hook")
        assertNull(store.getToken("g1", "https://ha.local/hook"))
        assertEquals("tok-g1-b", store.getToken("g1", "https://other.local/hook"))

        // removeAllForAction("g1") must purge all origins + legacy key for g1 without touching g10.
        store.removeAllForAction("g1")
        assertNull(store.getToken("g1", "https://other.local/hook"))
        assertNull(kv.getString("garage_token_g1"))
        assertEquals("tok-g10", store.getToken("g10", "https://ha.local/hook"))
    }
}
