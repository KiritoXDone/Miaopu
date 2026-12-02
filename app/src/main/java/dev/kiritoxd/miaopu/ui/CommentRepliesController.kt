package dev.kiritoxd.miaopu.ui

import androidx.compose.runtime.mutableStateMapOf
import dev.kiritoxd.miaopu.data.CommentPage
import dev.kiritoxd.miaopu.data.HupuAdapter
import dev.kiritoxd.miaopu.data.RatingTarget
import dev.kiritoxd.miaopu.data.mergeComments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal data class CommentRepliesEntry(
    val state: LoadState<CommentPage>,
    val isLoadingMore: Boolean = false,
    val paginationError: String? = null,
)

/** Owns an independent loading and pagination lifecycle for every expanded comment card. */
internal class CommentRepliesController(
    private val scope: CoroutineScope,
    private val adapter: HupuAdapter,
) {
    private val entries = mutableStateMapOf<String, CommentRepliesEntry>()
    private val jobs = mutableMapOf<String, Job>()

    fun entry(parentId: String): CommentRepliesEntry? = entries[parentId]

    fun open(target: RatingTarget, parentId: String) {
        if (parentId !in entries) loadInitial(target, parentId)
    }

    fun retry(target: RatingTarget, parentId: String) {
        if (parentId in entries) loadInitial(target, parentId)
    }

    fun loadMore(target: RatingTarget, parentId: String) {
        val entry = entries[parentId] ?: return
        if (entry.isLoadingMore) return
        val current = (entry.state as? LoadState.Ready)?.value ?: return
        val cursor = current.nextPublishTime ?: return
        entries[parentId] = entry.copy(isLoadingMore = true, paginationError = null)
        request(parentId) {
            val result = adapter.getCommentReplies(target, parentId, cursor)
            val next = result.data
            if (next == null) {
                entry.copy(paginationError = result.error?.message ?: "加载更多回复失败")
            } else {
                CommentRepliesEntry(LoadState.Ready(next.copy(
                    comments = mergeComments(current.comments, next.comments),
                    totalCount = maxOf(current.totalCount, next.totalCount),
                )))
            }
        }
    }

    fun clear() {
        val pending = jobs.values.toList()
        jobs.clear()
        pending.forEach(Job::cancel)
        entries.clear()
    }

    private fun loadInitial(target: RatingTarget, parentId: String) {
        entries[parentId] = CommentRepliesEntry(LoadState.Loading)
        request(parentId) {
            val result = adapter.getCommentReplies(target, parentId)
            CommentRepliesEntry(
                state = result.data?.let(LoadState<CommentPage>::Ready)
                    ?: LoadState.Failed(
                        message = result.error?.message ?: "展开回复失败",
                        retryable = result.error?.retryable == true,
                    ),
            )
        }
    }

    private fun request(parentId: String, load: suspend () -> CommentRepliesEntry) {
        jobs.remove(parentId)?.cancel()
        val request = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = load()
                ensureActive()
                entries[parentId] = result
            } finally {
                if (jobs[parentId] === coroutineContext[Job]) {
                    jobs.remove(parentId)
                    entries[parentId]?.takeIf { it.isLoadingMore }?.let {
                        entries[parentId] = it.copy(isLoadingMore = false)
                    }
                }
            }
        }
        jobs[parentId] = request
        request.start()
    }
}
