package dev.kiritoxd.miaopu.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kiritoxd.miaopu.data.HupuComment
import dev.kiritoxd.miaopu.data.RatingTarget
import dev.kiritoxd.miaopu.data.listKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val CommentOrderLabels = listOf("最热", "最新")

@Composable
fun CommentsScreen(viewModel: MiaopuViewModel, target: RatingTarget) {
    val currentTarget = viewModel.latestRatingTarget(target)
    var order by rememberSaveable(target.outBizType, target.outBizNo) { mutableIntStateOf(0) }
    var selectedScore by rememberSaveable(target.outBizType, target.outBizNo) { mutableIntStateOf(currentTarget.userScore) }
    var showCommentInput by remember { mutableStateOf(false) }
    var replyImmediately by remember { mutableStateOf(false) }
    var publishAttempt by remember { mutableStateOf(false) }
    var replyParent by remember { mutableStateOf<HupuComment?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    LaunchedEffect(publishAttempt, viewModel.isPublishingComment) {
        if (publishAttempt && !viewModel.isPublishingComment) {
            if (viewModel.lastCommentSubmissionSucceeded) { selectedScore = currentTarget.userScore; showCommentInput = false; keyboard?.hide() }
            publishAttempt = false
        }
    }
    val openReplies: (HupuComment) -> Unit = remember(viewModel, target) {
        { comment ->
            replyImmediately = false
            replyParent = comment
            viewModel.commentReplies.open(target, comment.id)
        }
    }
    val matchLabel = remember(viewModel, target.outBizType, target.outBizNo) {
        viewModel.commentMatchLabel()
    }
    Scaffold(containerColor = MiuixTheme.colorScheme.surface, modifier = Modifier.imePadding(), topBar = {
        SmallTopAppBar(title = "选手评分", navigationIcon = {
            TopBarIconButton(onClick = viewModel::goBack) { Icon(MiaopuIcons.ChevronLeft, "返回评分") }
        })
    }) { padding ->
        val state = viewModel.commentState
        val page = (state as? LoadState.Ready)?.value
        val targetKey = target.outBizType to target.outBizNo
        val preparedState = key(targetKey) {
            produceState<PreparedCommentFeed?>(null, page, order) {
                val currentPage = page ?: run { value = null; return@produceState }
                value = withContext(Dispatchers.Default) { prepareCommentFeed(currentPage, order) }
            }
        }
        val prepared = preparedState.value
        val comments = prepared?.comments
        val visibleOrder = prepared?.order ?: order
        val preparing = prepared == null || prepared.order != order || prepared.page != page
        if (page != null && comments != null && !preparing) {
            LaunchedEffect(target.outBizType, target.outBizNo, page.comments.size, page.nextPublishTime, page.hasMore, viewModel.commentPaginationError) {
                if (!page.hasMore || page.nextPublishTime == null || viewModel.commentPaginationError != null) return@LaunchedEffect
                snapshotFlow {
                    val layout = listState.layoutInfo
                    layout.totalItemsCount > 0 && (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) >= layout.totalItemsCount - 3
                }.filter { it }.first()
                viewModel.loadMoreComments(target)
            }
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), state = listState,
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            item(key = "player", contentType = "player") {
                PlayerIdentityCard(currentTarget, matchLabel, selectedScore,
                    canSelectScore = viewModel.isLoggedIn && !viewModel.isPublishingComment,
                    onScoreChange = { selectedScore = it; showCommentInput = true }, onLogin = { if (!viewModel.isLoggedIn) viewModel.openLogin() })
            }
            when (state) {
                LoadState.Loading -> item(key = "loading", contentType = "notice") {
                    DetailNotice("正在加载评论", loading = true)
                }
                is LoadState.Failed -> item(key = "error", contentType = "notice") {
                    DetailNotice(state.message, onRetry = if (state.retryable) viewModel::retry else null)
                }
                is LoadState.Ready -> {
                    item(key = "heading", contentType = "heading") {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 18.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (preparing) "正在整理评论…" else "全部评论 ${state.value.totalCount}", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Box(Modifier.width(130.dp)) { DetailOrderSelector(visibleOrder, labels = CommentOrderLabels) { order = it } }
                        }
                    }
                    val visibleComments = comments
                    if (visibleComments == null) item(key = "sorting", contentType = "notice") {
                        DetailNotice("正在整理评论", loading = true)
                    }
                    else if (visibleComments.isEmpty()) item(key = "empty", contentType = "notice") { DetailNotice("还没有评论，来说说你的看法") }
                    itemsIndexed(visibleComments.orEmpty(), key = { _, comment -> "comment-${comment.listKey}" }, contentType = { _, _ -> "comment" }) { _, comment ->
                        PlayerCommentCard(comment, viewModel.commentActions,
                            onLike = { if (viewModel.isLoggedIn) viewModel.commentActions.toggleLike(comment) else viewModel.openLogin() },
                            onReply = { openReplies(comment); replyImmediately = true },
                            onReplies = { openReplies(comment) })
                    }
                    item(key = "pagination", contentType = "notice") {
                        if (viewModel.commentPaginationError != null) TextButton("重新加载评论", onClick = { viewModel.loadMoreComments(target) }, modifier = Modifier.padding(horizontal = 16.dp))
                        else if (state.value.hasMore && state.value.nextPublishTime != null) Text(if (viewModel.isLoadingMoreComments) "正在加载…" else "上滑加载更多", Modifier.padding(16.dp), fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }
        }
        CommentRepliesSheet(viewModel, target, replyParent, replyImmediately) { replyParent = null; keyboard?.hide() }
        RatingCommentSheet(showCommentInput, viewModel, currentTarget, selectedScore,
            onPublish = {
                publishAttempt = true
                viewModel.publishComment(currentTarget, selectedScore.takeIf { currentTarget.canScore && it > 0 && it != currentTarget.userScore })
            }, onDismiss = { showCommentInput = false; keyboard?.hide() })
    }
}
