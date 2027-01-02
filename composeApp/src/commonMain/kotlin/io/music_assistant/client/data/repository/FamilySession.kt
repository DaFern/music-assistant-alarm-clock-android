package io.music_assistant.client.data.repository

import io.music_assistant.client.api.Request
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.data.model.client.items.Track
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.model.server.Scope
import io.music_assistant.client.data.model.server.events.ProviderEvent
import io.music_assistant.client.data.model.server.events.QueueItemsUpdatedEvent
import io.music_assistant.client.data.model.server.events.QueueUpdatedEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal enum class Explicit(val enabled: Boolean, val clean: Boolean? = null) {
    UNMARKED(true), MANUAL(false), DETECTED(false, true), CLEAN(true, false);

    val marked get() = this == MANUAL || this == DETECTED

    companion object {
        fun parse(value: String?) = entries.firstOrNull { it.name.lowercase() == value }
    }
}

internal data class Recording(val provider: String, val id: String)

internal fun Track.recording(): Recording? {
    if (provider.isBlank() || itemId.isBlank()) return null
    if (provider == "library") return Recording(provider, itemId)
    val instances = providerMappings.orEmpty()
        .filter { it.providerDomain == provider && it.itemId == itemId }
        .map { it.providerInstance }.distinct()
    if (instances.size > 1) return null
    return Recording(instances.singleOrNull() ?: provider, itemId)
}

internal class Rating(val status: Explicit, val revision: String)

private fun JsonObject.text(key: String) =
    (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

internal fun JsonObject.libraryLabel(): String {
    if (text("status") == "named") return text("display_name")?.trim() ?: "Unknown"
    if (get("display_name") != JsonNull) return "Unknown"
    return when (text("status")) {
        "shared" -> "Shared"
        "private" -> "Private"
        "external" -> "External"
        "empty" -> "None"
        else -> "Unknown"
    }
}

private fun JsonObjectBuilder.change(status: Explicit) {
    put("enabled", status.enabled)
    status.clean?.let { put("clean", it) }
}

/** Owned by one authenticated composition. All subscriptions and updates run on its UI scope. */
internal class FamilySession(
    private val api: ServiceClient,
    private val scope: CoroutineScope,
    private val permissions: GrantedScopes,
    val capabilities: FamilyCapabilities,
    private val current: () -> Boolean,
) {
    val canControl = permissions.canControlQueues
    val canEdit = canControl && permissions.canEditLibrary && permissions.has(Scope.LIBRARY_READ)
    val canRead = capabilities.ratings && permissions.has(Scope.LIBRARY_READ)
    val canEditTrack = canRead && capabilities.editTrack && canEdit
    val canReadProfile = capabilities.profile && permissions.has("queues.read")
    val failed = MutableStateFlow(false)
    private val writing = MutableStateFlow<Set<Any>>(emptySet())
    val busy: StateFlow<Set<Any>> = writing

    private class Row {
        val rating = MutableStateFlow<Rating?>(null)
        var refs = 0
        var generation = 0
    }

    private val rows = mutableMapOf<Recording, Row>()
    private val queued = mutableSetOf<Recording>()

    suspend fun listen() {
        api.events.filterIsInstance<ProviderEvent>().filter { it.objectId == "family_explicit" }
            .collect { refresh() }
    }

    suspend fun watchProfile(queue: String, show: (String) -> Unit) = kotlinx.coroutines.coroutineScope {
        if (!canReadProfile) return@coroutineScope
        var lookup: kotlinx.coroutines.Job? = null
        fun reload() {
            lookup?.cancel()
            show("Unknown")
            lookup = launch {
                delay(60)
                val response = read(Request("player_queues/playback_profile", buildJsonObject {
                    put("queue_id", queue)
                }))
                if (isActive && current()) show(response?.libraryLabel() ?: "Unknown")
            }
        }
        reload()
        api.events.filter {
            (it is QueueUpdatedEvent || it is QueueItemsUpdatedEvent) && it.objectId == queue
        }.collect { reload() }
    }

    fun attach(key: Recording): StateFlow<Rating?> {
        val row = rows.getOrPut(key) { Row() }
        if (row.refs++ == 0) schedule(key, row)
        return row.rating
    }

    fun detach(key: Recording) {
        val row = rows[key] ?: return
        if (--row.refs == 0) rows.remove(key)
    }

    private fun refresh() = rows.forEach { (key, row) -> schedule(key, row) }

    private fun schedule(key: Recording, row: Row) {
        row.generation++
        row.rating.value = null
        val start = queued.isEmpty()
        queued.add(key)
        if (start) scope.launch {
            delay(35)
            val batch = queued.filter { it in rows }
            queued.clear()
            if (!current() || !canRead) return@launch
            for ((provider, keys) in batch.groupBy { it.provider }) {
                for (page in keys.chunked(50)) {
                    val snapshot = page.associateWith { rows.getValue(it).let { row -> row to row.generation } }
                    launch pageLoad@{
                        val result = read(Request("player_queues/track_ratings", buildJsonObject {
                            put("provider", provider)
                            put("item_ids", JsonArray(page.map { JsonPrimitive(it.id) }))
                        })) ?: return@pageLoad
                        for ((recording, version) in snapshot) {
                            val (target, generation) = version
                            if (rows[recording] !== target || target.generation != generation) continue
                            val value = result[recording.id] as? JsonObject ?: continue
                            val status = Explicit.parse(value.text("status")) ?: continue
                            target.rating.value = Rating(status, value.text("revision") ?: continue)
                        }
                    }
                }
            }
        }
    }

    private suspend fun read(request: Request): JsonObject? {
        if (!current()) return null
        val answer = api.sendRequest(request).getOrNull() ?: return null
        return if (!current() || answer.isError) null else answer.result as? JsonObject
    }

    fun edit(key: Recording, rating: Rating) {
        if (!canEditTrack || rows[key]?.rating?.value !== rating) return
        write(key, Request("player_queues/mark_track_explicit", buildJsonObject {
            put("provider", key.provider)
            put("item_id", key.id)
            put("revision", rating.revision)
            change(rating.status)
        }))
    }

    fun editPlaying(queue: String, item: String, status: Explicit) {
        if (!capabilities.editPlaying || !canControl || (status.clean != null && !canEdit)) return
        write(queue, Request("player_queues/mark_explicit", buildJsonObject {
            put("queue_id", queue)
            put("queue_item_id", item)
            change(status)
        }))
    }

    fun guard(queue: String, enabled: Boolean) {
        if (!capabilities.guard || !canControl) return
        write(queue, Request("player_queues/family_mode", buildJsonObject {
            put("queue_id", queue)
            put("enabled", enabled)
        }))
    }

    private fun write(key: Any, request: Request) {
        if (!current() || key in writing.value) return
        writing.value += key
        scope.launch {
            try {
                if (!current()) return@launch
                val answer = api.sendRequest(request).getOrNull()
                if (current()) {
                    if (answer == null || answer.isError) failed.value = true
                    if (request.command != "player_queues/family_mode") refresh()
                }
            } finally {
                writing.value -= key
            }
        }
    }
}
