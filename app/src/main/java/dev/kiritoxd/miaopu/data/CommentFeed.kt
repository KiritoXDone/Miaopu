package dev.kiritoxd.miaopu.data

internal val HupuComment.listKey: String
    get() = id.ifBlank { "${subjectId}:${author}:${content}" }

internal fun mergeComments(
    existing: List<HupuComment>,
    incoming: List<HupuComment>,
): List<HupuComment> = (existing + incoming).distinctBy(HupuComment::listKey)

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
