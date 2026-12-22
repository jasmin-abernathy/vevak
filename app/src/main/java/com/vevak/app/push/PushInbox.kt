/* SPDX-License-Identifier: GPL-3.0-or-later */
package com.vevak.app.push

import kotlinx.coroutines.flow.MutableStateFlow

/** RAM only. One latest item, never a route or persistent destination/coordinate history. */
internal object PushInbox {
    data class Item(val contactId: String, val identity: String, val text: String, val timestamp: Long = System.currentTimeMillis())
    val latest = MutableStateFlow<Item?>(null)
    val receipt = MutableStateFlow<Item?>(null)
    private data class Pending(val identity: String, val expires: Long)
    private val pending = mutableMapOf<String, Pending>()
    @Synchronized fun track(id: String, identity: String) {
        val now = System.currentTimeMillis()
        pending.entries.removeAll { it.value.expires <= now }
        if (pending.size >= 32) return
        pending[id] = Pending(identity, now + 240_000L)
    }
    @Synchronized fun confirm(id: String, identity: String): Boolean {
        val entry = pending[id] ?: return false
        if (entry.identity != identity || entry.expires <= System.currentTimeMillis()) return false
        pending.remove(id)
        return true
    }
    @Synchronized fun clear() { pending.clear(); latest.value = null; receipt.value = null }
}
