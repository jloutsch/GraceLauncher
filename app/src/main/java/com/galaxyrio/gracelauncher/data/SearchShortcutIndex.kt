package com.galaxyrio.gracelauncher.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Confined to the owner's scope dispatcher (the main thread in the launcher). */
internal class SearchShortcutIndex<Owner, Item>(
    private val scope: CoroutineScope,
    private val keyOf: (Owner) -> String,
    private val isOwner: (Owner) -> Boolean,
    private val presentationChanged: (Owner, Owner) -> Boolean,
    private val load: suspend (Owner) -> List<Item>?,
) {
    private class Entry<O>(var owner: O, var job: Job? = null)

    private val owners = mutableMapOf<String, Entry<Owner>>()
    private val dirty = mutableSetOf<String>()
    private var catalog: List<Owner>? = null
    private val results = MutableStateFlow<Map<String, List<Item>>>(emptyMap())
    val items = results.asStateFlow()
    private val permits = Semaphore(3)
    private var active = false

    fun activate(current: List<Owner>) {
        active = true
        if (catalog != current) {
            val byKey = current.asSequence().filter(isOwner).associateBy(keyOf)
            removeIf { keyOf(it) !in byKey }
            for ((key, owner) in byKey) {
                val entry = owners.getOrPut(key) { dirty.add(key); Entry(owner) }
                if (presentationChanged(entry.owner, owner)) reset(key, entry)
                entry.owner = owner
            }
        }
        catalog = current
        for (key in dirty.toList()) schedule(key, owners.getValue(key))
    }

    fun pause() {
        active = false
        for (key in dirty) {
            val entry = owners.getValue(key)
            entry.job?.cancel()
            entry.job = null
        }
    }

    fun clear() {
        pause()
        owners.clear()
        catalog = null
        dirty.clear()
        results.value = emptyMap()
    }

    fun removeIf(matches: (Owner) -> Boolean) {
        val removed = owners.filterValues { matches(it.owner) }.keys
        if (removed.isEmpty()) return
        for (key in removed) {
            owners.remove(key)?.job?.cancel()
            dirty.remove(key)
        }
        catalog = null
        results.value -= removed
    }

    fun invalidate(matches: (Owner) -> Boolean, presentationOnly: Boolean = false) {
        for ((key, entry) in owners) {
            if (!matches(entry.owner)) continue
            // A style change has nothing to render for a known empty owner.
            if (presentationOnly && key !in dirty && key !in results.value) continue
            reset(key, entry)
            schedule(key, entry)
        }
    }

    private fun reset(key: String, entry: Entry<Owner>) {
        entry.job?.cancel()
        entry.job = null
        dirty.add(key)
        if (key in results.value) results.value -= key
    }

    private fun schedule(key: String, entry: Entry<Owner>) {
        if (!active || entry.job != null) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val items = permits.withPermit { load(entry.owner) }
                ensureActive()
                if (items != null) {
                    // A successful empty query is cached too. Failed loads retry on the next activation.
                    dirty.remove(key)
                    if (items.isNotEmpty()) results.value += key to items
                }
            } finally {
                if (entry.job === coroutineContext[Job]) entry.job = null
            }
        }
        entry.job = job
        job.start()
    }
}
