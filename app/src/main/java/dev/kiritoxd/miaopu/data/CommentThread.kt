package dev.kiritoxd.miaopu.data

import androidx.compose.runtime.Immutable

@Immutable
internal data class CommentThreadRow(
    val comment: HupuComment,
    val depth: Int,
    val ancestorContinues: List<Boolean>,
    val hasNextSibling: Boolean,
)

private class PendingThreadNode(
    val comment: HupuComment,
    val depth: Int,
    val ancestors: List<Boolean>,
    val next: Boolean,
)

/** Stable depth-first order; missing parents and malformed cycles never hide a comment. */
internal fun commentThreadRows(root: HupuComment, replies: List<HupuComment>, checkActive: () -> Unit = {}): List<CommentThreadRow> {
    checkActive()
    if (replies.isEmpty()) return emptyList()

    val byId = HashMap<String, HupuComment>(replies.size * 2 + 2)
    byId[root.id] = root
    val unique = ArrayList<HupuComment>(replies.size)
    for (reply in replies) {
        checkActive()
        if (reply.id != root.id && byId.putIfAbsent(reply.id, reply) == null) {
            unique.add(reply)
        }
    }
    if (unique.isEmpty()) return emptyList()

    val children = HashMap<String, ArrayList<HupuComment>>()
    for (reply in unique) {
        checkActive()
        val parentId = reply.parentCommentId?.takeIf { it != reply.id && byId.containsKey(it) } ?: root.id
        children.getOrPut(parentId) { ArrayList(2) }.add(reply)
    }

    val visited = HashSet<String>(unique.size * 2 + 2)
    visited.add(root.id)
    val result = ArrayList<CommentThreadRow>(unique.size)
    val stack = ArrayDeque<PendingThreadNode>(unique.size.coerceAtMost(64))

    fun enqueue(items: List<HupuComment>, depth: Int, ancestors: List<Boolean>) {
        for (index in items.lastIndex downTo 0) {
            checkActive()
            stack.addLast(PendingThreadNode(items[index], depth, ancestors, index != items.lastIndex))
        }
    }

    fun drain() {
        while (stack.isNotEmpty()) {
            checkActive()
            val row = stack.removeLast()
            val raw = row.comment
            if (!visited.add(raw.id)) continue
            val comment = if (raw.parentAuthor != null) {
                raw
            } else {
                val resolved = raw.parentCommentId?.let { byId[it]?.author }
                if (resolved != null) raw.copy(parentAuthor = resolved) else raw
            }
            result.add(CommentThreadRow(comment, row.depth, row.ancestors, row.next))
            val childList = children[comment.id]
            if (!childList.isNullOrEmpty()) {
                val nextAncestors = ArrayList<Boolean>(row.ancestors.size + 1)
                nextAncestors.addAll(row.ancestors)
                nextAncestors.add(row.next)
                enqueue(childList, row.depth + 1, nextAncestors)
            }
        }
    }

    children[root.id]?.let { enqueue(it, 1, emptyList()) }
    drain()
    if (visited.size <= unique.size) {
        for (reply in unique) {
            checkActive()
            if (reply.id !in visited) {
                stack.addLast(PendingThreadNode(reply, 1, emptyList(), false))
                drain()
            }
        }
    }
    return result
}
