package com.shoppinglist.mobile.ui

import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ReplayQueueTest {
    @Test
    fun undoHoldsOnlyThisDeleteAndLaterChangesInItsList() {
        val first = PendingOperation("delete_item", "first", 1, 42)
        val held = PendingOperation("delete_item", "undo", 1, 43)
        val clear = PendingOperation("clear_list", "clear", 1)
        val other = PendingOperation("clear_list", "other", 2)
        val queue = listOf(first, held, clear, other)
        assertEquals(listOf(first, other), queue.readyForReplay("undo"))
        assertEquals(queue, queue.readyForReplay(null))
        assertEquals(listOf(first, clear, other), (queue - held).readyForReplay(null))
    }

    @Test
    fun createResponseRebindsEditsAndDeletionWithoutReplacingTheirIds() {
        val create = PendingOperation("create_item", "add", 1, -1)
        val edit = PendingOperation("update_item", "edit", 1, -1, isChecked = true)
        val delete = PendingOperation("delete_item", "remove", 1, -1)
        val item = com.shoppinglist.mobile.data.ShoppingItemDto(42, "Milk", "", false, "server")
        val pending = listOf(create, edit, delete).afterItemAck(create, item)
        assertEquals(listOf(edit, delete).map { it.copy(itemId = 42, baseUpdatedAt = "server") }, pending)
    }

    @Test
    fun missingItemDoesNotBlockAnotherListOrRemoveNewChanges() = runBlocking {
        val missing = PendingOperation("update_item", "missing", listId = 1, itemId = 10)
        val following = PendingOperation("clear_list", "following", listId = 1)
        val other = PendingOperation("update_item", "other", listId = 2, itemId = 20)
        val newEdit = PendingOperation("create_item", "new", listId = 2)
        val pending = mutableListOf(missing, following, other)
        val sent = mutableListOf<PendingOperation>()

        val conflicts = replayQueue(
            operations = pending.toList(),
            isPending = { it in pending },
            findConflict = { null },
            send = {
                sent += it
                if (it == missing) throw httpError(404)
                pending += newEdit
            },
            rejected = { op, _ -> SyncConflict(op.clientOperationId!!, "Milk", "2", "Missing", false) },
            acknowledge = { pending.remove(it) }
        )

        assertEquals(listOf(missing, other), sent)
        assertEquals(listOf(missing, following, newEdit), pending)
        assertEquals(listOf("missing"), conflicts.map { it.clientOperationId })
    }

    @Test
    fun partialReplayKeepsUnsentOperationsAfterNetworkFailure() = runBlocking {
        val completed = PendingOperation("delete_item", "already-deleted", listId = 1, itemId = 10)
        val failed = PendingOperation("create_item", "failed", listId = 2)
        val pending = mutableListOf(completed, failed)
        val error = runCatching {
            replayQueue(
                operations = pending.toList(),
                isPending = { it in pending },
                findConflict = { null },
                send = { if (it == completed) throw httpError(404) else throw IOException("network") },
                rejected = { _, _ -> error("Deletion already happened") },
                acknowledge = { pending.remove(it) }
            )
        }.exceptionOrNull()
        assertEquals("network", error?.message)
        assertEquals(listOf(failed), pending)
    }

    private fun httpError(code: Int): HttpException = HttpException(Response.error<Unit>(code, "".toResponseBody()))
}
