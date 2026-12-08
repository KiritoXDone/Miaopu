package dev.kiritoxd.miaopu.data

internal val HupuComment.listKey: String
    get() = id.ifBlank { "${subjectId}:${author}:${content}" }

internal fun mergeComments(
    existing: List<HupuComment>,
    incoming: List<HupuComment>,
): List<HupuComment> {
    val total = existing.size + incoming.size
    if (total == 0) return emptyList()
    val seen = HashSet<String>(total * 2)
    val result = ArrayList<HupuComment>(total)
    for (comment in existing) {
        if (seen.add(comment.listKey)) result.add(comment)
    }
    for (comment in incoming) {
        if (seen.add(comment.listKey)) result.add(comment)
    }
    return result
}

/** Returns the replied-to user only when this is a reply to another child reply. */
fun HupuComment.nestedReplyTarget(rootCommentId: String): String? =
    if (parentCommentId != null && parentCommentId != rootCommentId) {
        when {
            parentDeleted || parentCanSee == false -> "已删除内容"
            else -> parentAuthor
        }
    } else {
        null
    }
