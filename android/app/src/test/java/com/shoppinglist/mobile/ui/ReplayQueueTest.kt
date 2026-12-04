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
