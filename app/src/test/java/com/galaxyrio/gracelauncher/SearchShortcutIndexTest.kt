package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.SearchShortcutIndex
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class SearchShortcutIndexTest {
    private data class Owner(val key: String, val isApp: Boolean = true)

    @Test fun reopensReuseReadyAndEmptyOwnersAndOnlyRefreshChangedPackages() = runBlocking {
        val calls = mutableListOf<String>()
        val index = SearchShortcutIndex(this, Owner::key, Owner::isApp, { _, _ -> false }) { owner ->
            calls += owner.key
            if (owner.key == "empty") emptyList() else listOf("result")
        }
        val catalog = listOf(Owner("chat"), Owner("work:chat"), Owner("empty"), Owner("savedShortcut", false))
        index.activate(catalog)
        yield()
        assertEquals(setOf("chat", "work:chat"), index.items.value.keys)
        assertEquals(3, calls.size)
        index.pause()
        index.activate(catalog)
        yield()
        assertEquals(3, calls.size)
        index.pause()
        index.invalidate({ it.key == "chat" })
        yield()
        assertEquals(3, calls.size)
        assertEquals(setOf("work:chat"), index.items.value.keys)
        index.activate(catalog)
        yield()
        assertEquals(listOf("chat", "work:chat", "empty", "chat"), calls)
        index.invalidate({ it.key == "empty" }, presentationOnly = true)
        index.activate(catalog)
        yield()
        assertEquals(4, calls.size)
    }

    @Test fun catalogChangesDuringLoadsAndStaleCompletionsCannotChangeNewResults() = runBlocking {
        withTimeout(5_000) {
            val release = CompletableDeferred<Unit>()
            val started = CompletableDeferred<Unit>()
            var loads = 0
            val index = SearchShortcutIndex(this, Owner::key, Owner::isApp, { _, _ -> false }) { owner ->
                if (owner.key == "chat" && ++loads == 1) {
                    started.complete(Unit)
                    withContext(NonCancellable) { release.await() }
                    listOf("old")
                } else listOf("new")
            }
            index.activate(listOf(Owner("chat"), Owner("removed")))
            started.await()
            try {
                index.activate(listOf(Owner("chat"), Owner("added")))
                index.invalidate({ it.key == "chat" })
                yield()
                val expected = mapOf("chat" to listOf("new"), "added" to listOf("new"))
                assertEquals(expected, index.items.value)
                release.complete(Unit)
                yield()
                assertEquals(expected, index.items.value)
            } finally {
                release.complete(Unit)
            }
        }
    }
}
