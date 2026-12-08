package dev.kiritoxd.miaopu.data

import java.util.TimeZone

object HupuJsonParser {
    private val EMPTY_SCORE_DISTRIBUTION: Map<Int, Int> = mapOf(
        2 to 0,
        4 to 0,
        6 to 0,
        8 to 0,
        10 to 0,
    )

    fun schedule(json: String, esport: Esport): Schedule {
        val reader = FastJsonReader(json)
        val timeZone = TimeZone.getDefault()
        var hasResult = false
        var anchorMatchId: String? = null
        var days: MutableList<ScheduleDay>? = null

        reader.readObject { key ->
            if (key == "result") {
                hasResult = reader.readObjectOrNull { resultKey ->
                    when (resultKey) {
                        "anchorMatchId" -> anchorMatchId = reader.nextNonBlankStringOrNull()
                        "dayGameData" -> {
                            val parsedDays = ArrayList<ScheduleDay>(16)
                            reader.readArrayOrNull {
                                parseScheduleDay(reader, esport, timeZone)?.let(parsedDays::add)
                            }
                            days = parsedDays
                        }
                        else -> reader.skipValue()
                    }
                }
            } else {
                reader.skipValue()
            }
        }
        if (!hasResult) error("响应缺少 result")

        val finalDays = days ?: emptyList()
        val retainedAnchor = anchorMatchId?.takeIf { anchor ->
            containsMatchAnchor(finalDays, anchor)
        }
        return Schedule(
            anchorMatchId = retainedAnchor,
            days = finalDays,
        )
    }

    private fun parseScheduleDay(reader: FastJsonReader, esport: Esport, timeZone: TimeZone): ScheduleDay? {
        var date = ""
        var label = ""
        var matches: MutableList<MatchSummary>? = null
        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "dayTime" -> date = reader.nextNonBlankStringOrNull().orEmpty()
                "dateBlock" -> label = reader.nextNonBlankStringOrNull().orEmpty()
                "matchData" -> {
                    val list = ArrayList<MatchSummary>(8)
                    reader.readArrayOrNull {
                        parseMatch(reader, esport, timeZone)
                            ?.takeUnless { it.isSchedulePlaceholder() }
                            ?.let(list::add)
                    }
                    matches = list
                }
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        val finalMatches = matches
        if (finalMatches.isNullOrEmpty()) return null
        return ScheduleDay(date = date, label = label, matches = finalMatches)
    }

    private fun parseMatch(reader: FastJsonReader, esport: Esport, timeZone: TimeZone): MatchSummary? {
        var startMillis = 0L
        var matchId = ""
        var rawUniqueKey: String? = null
        var businessType: String? = null
        var matchName: String? = null
        var introduction = ""
        var status: String? = null
        var scoreCountText: String? = null
        var outBizType: String? = null
        var outBizNo: String? = null
        var featured: FeaturedPlayer? = null
        var matchType: String? = null
        var statusCode: String? = null
        var liveRoomLink: String? = null
        var teams: List<Team> = emptyList()

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "matchStartTimeStamp" -> startMillis = reader.nextLongOrNull() ?: 0L
                "matchId" -> matchId = reader.nextNonBlankStringOrNull().orEmpty()
                "uniqueKey" -> rawUniqueKey = reader.nextNonBlankStringOrNull()
                "businessType" -> businessType = reader.nextNonBlankStringOrNull()
                "matchName" -> matchName = reader.nextNonBlankStringOrNull()
                "matchIntroduction" -> introduction = reader.nextNonBlankStringOrNull().orEmpty()
                "matchStatusDesc" -> status = reader.nextNonBlankStringOrNull()
                "scoreCountText" -> scoreCountText = reader.nextNonBlankStringOrNull()
                "matchType" -> matchType = reader.nextNonBlankStringOrNull()
                "matchStatus" -> statusCode = reader.nextNonBlankStringOrNull()
                "liveRoomLink" -> liveRoomLink = reader.nextNonBlankStringOrNull()
                "againstInfo" -> teams = parseAgainstInfo(reader)
                "scoreItemKey" -> {
                    reader.readObjectOrNull { skKey ->
                        when (skKey) {
                            "outBizType" -> outBizType = reader.nextNonBlankStringOrNull()
                            "outBizNo" -> outBizNo = reader.nextNonBlankStringOrNull()
                            else -> reader.skipValue()
                        }
                    }
                }
                "scoreItemInfo" -> featured = parseFeaturedPlayer(reader)
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null

        val uniqueKey = rawUniqueKey
            ?: businessType?.takeIf { matchId.isNotBlank() }?.let { "$it:$matchId" }
            ?: matchId
        return MatchSummary(
            id = matchId.ifBlank { uniqueKey },
            esport = esport,
            name = matchName ?: "比赛",
            introduction = introduction,
            status = status ?: "待定",
            startTimeMillis = startMillis,
            startTimeLabel = formatTime(startMillis, timeZone),
            teams = teams,
            scoreCountText = scoreCountText,
            outBizType = outBizType,
            outBizNo = outBizNo,
            featuredPlayer = featured,
            matchType = matchType,
            statusCode = statusCode,
            liveRoomLink = liveRoomLink,
            uniqueKey = uniqueKey,
        )
    }

    private fun parseAgainstInfo(reader: FastJsonReader): List<Team> {
        var winnerId: String? = null
        var rawTeams: MutableList<Team>? = null
        reader.readObjectOrNull { key ->
            when (key) {
                "winnerMemberId" -> winnerId = reader.nextNonBlankStringOrNull()
                "memberInfos" -> {
                    val list = ArrayList<Team>(2)
                    reader.readArrayOrNull {
                        parseTeamMember(reader)?.let(list::add)
                    }
                    rawTeams = list
                }
                else -> reader.skipValue()
            }
        }
        val list = rawTeams ?: return emptyList()
        val winner = winnerId
        if (!winner.isNullOrBlank()) {
            for (i in list.indices) {
                val team = list[i]
                if (team.id == winner) {
                    list[i] = team.copy(winner = true)
                }
            }
        }
        return list
    }

    private fun parseTeamMember(reader: FastJsonReader): Team? {
        var id = ""
        var name: String? = null
        var logoUrl: String? = null
        var score: String? = null
        var extraScore: String? = null
        var bigScore: String? = null
        var type: String? = null
        var description: String? = null

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "memberId" -> id = reader.nextNonBlankStringOrNull().orEmpty()
                "memberName" -> name = reader.nextNonBlankStringOrNull()
                "memberLogo" -> logoUrl = HupuUrls.imageUrl(reader.nextNonBlankStringOrNull())
                "memberBaseScore" -> score = reader.nextNonBlankStringOrNull()
                "memberExtraScore" -> extraScore = reader.nextNonBlankStringOrNull()
                "memberBigScore" -> bigScore = reader.nextNonBlankStringOrNull()
                "memberType" -> type = reader.nextNonBlankStringOrNull()
                "memberDesc" -> description = reader.nextNonBlankStringOrNull()
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        if (id.isBlank() && name.isNullOrBlank() && logoUrl.isNullOrBlank() && score.isNullOrBlank()) {
            return null
        }
        return Team(
            id = id,
            name = name ?: "待定",
            logoUrl = logoUrl,
            score = score,
            winner = false,
            extraScore = extraScore,
            bigScore = bigScore,
            type = type,
            description = description,
        )
    }

    private fun parseFeaturedPlayer(reader: FastJsonReader): FeaturedPlayer? {
        var name: String? = null
        var logoUrl: String? = null
        var score: String? = null
        var hotComment: String? = null
        var scoreCountText: String? = null
        var outBizType: String? = null
        var outBizNo: String? = null
        var jumpLink: String? = null
        var teamLogoUrl: String? = null

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "name" -> name = reader.nextNonBlankStringOrNull()
                "logo" -> logoUrl = reader.nextNonBlankStringOrNull()
                "scoreNum" -> score = reader.nextNonBlankStringOrNull()
                "hotComment" -> hotComment = reader.nextNonBlankStringOrNull()
                "scoreCountText" -> scoreCountText = reader.nextNonBlankStringOrNull()
                "scoreOutBizType" -> outBizType = reader.nextNonBlankStringOrNull()
                "scoreOutBizNo" -> outBizNo = reader.nextNonBlankStringOrNull()
                "jumpLink" -> jumpLink = reader.nextNonBlankStringOrNull()
                "teamLogo" -> teamLogoUrl = HupuUrls.imageUrl(reader.nextNonBlankStringOrNull())
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        val resolvedName = name ?: return null
        return FeaturedPlayer(
            name = resolvedName,
            logoUrl = logoUrl,
            score = score,
            hotComment = hotComment,
            scoreCountText = scoreCountText,
            outBizType = outBizType,
            outBizNo = outBizNo,
            jumpLink = jumpLink,
            teamLogoUrl = teamLogoUrl,
        )
    }

    private fun containsMatchAnchor(days: List<ScheduleDay>, anchor: String): Boolean {
        for (day in days) {
            for (match in day.matches) {
                if (match.id == anchor || match.uniqueKey == anchor) return true
            }
        }
        return false
    }

    private fun MatchSummary.isSchedulePlaceholder(): Boolean {
        val explicitlyOffSeason = introduction.contains("休赛期") ||
            introduction.contains("休赛日") ||
            name.contains("休赛期") ||
            name.contains("休赛日")
        if (explicitlyOffSeason) return true
        return teams.isEmpty() &&
            !matchType.equals("against", ignoreCase = true) &&
            introduction.trimStart().startsWith("讨论室")
    }

    private class ParsedNodeInfo(
        val name: String?,
        val bizType: String?,
        val bizId: String?,
        val description: String?,
        val imageUrl: String?,
        val target: RatingTarget?,
    )

    private class ParsedGroupWrapper(
        val node: ParsedNodeInfo?,
        val nodeId: Long?,
        val subNodeCount: Int,
        val hasSubNodes: Boolean,
        val subTargets: List<RatingTarget>,
    )

    fun ratingDetail(json: String): RatingDetail {
        val reader = FastJsonReader(json)
        var hasData = false
        var selfNode: ParsedNodeInfo? = null
        var selfNodeId: Long? = null
        var detailNode: ParsedNodeInfo? = null
        var pageTotalCount = 0
        var groupWrappers: MutableList<ParsedGroupWrapper>? = null

        reader.readObject { key ->
            if (key == "data") {
                hasData = reader.readObjectOrNull { dataKey ->
                    when (dataKey) {
                        "self" -> {
                            reader.readObjectOrNull { selfKey ->
                                when (selfKey) {
                                    "node" -> selfNode = parseNodeInfo(reader)
                                    "nodeId" -> selfNodeId = reader.nextLongOrNull()
                                    else -> reader.skipValue()
                                }
                            }
                        }
                        "detail" -> detailNode = parseNodeInfo(reader)
                        "pageResult" -> {
                            reader.readObjectOrNull { prKey ->
                                when (prKey) {
                                    "totalCount" -> pageTotalCount = reader.nextInt(0)
                                    "data" -> {
                                        val wrappers = ArrayList<ParsedGroupWrapper>(8)
                                        reader.readArrayOrNull {
                                            parseGroupWrapper(reader)?.let(wrappers::add)
                                        }
                                        groupWrappers = wrappers
                                    }
                                    else -> reader.skipValue()
                                }
                            }
                        }
                        else -> reader.skipValue()
                    }
                }
            } else {
                reader.skipValue()
            }
        }
        if (!hasData) error("响应缺少 data")

        val title = selfNode?.name ?: detailNode?.name ?: "选手评分"
        val stages = ArrayList<RatingStage>()
        val flatTargets = ArrayList<RatingTarget>()
        val seen = HashSet<String>()

        groupWrappers?.forEach { wrapper ->
            val groupNode = wrapper.node
            val groupName = groupNode?.name ?: "评分"
            val groupTarget = groupNode?.target?.withWrapperNodeId(wrapper.nodeId)

            if (groupTarget?.canScore == true && groupTarget.isRenderable && !wrapper.hasSubNodes) {
                if (seen.add(groupTarget.key)) {
                    flatTargets.add(groupTarget.copy(stageName = "全场"))
                }
                return@forEach
            }

            val targets = ArrayList<RatingTarget>(wrapper.subTargets.size + 1)
            if (groupTarget != null && groupTarget.canScore && groupTarget.isRenderable) {
                if (seen.add(groupTarget.key)) targets.add(groupTarget.copy(stageName = groupName))
            }
            for (subTarget in wrapper.subTargets) {
                if (seen.add(subTarget.key)) {
                    targets.add(subTarget.copy(stageName = groupName))
                }
            }
            if (targets.isNotEmpty()) {
                stages.add(
                    RatingStage(
                        name = groupName,
                        targets = targets,
                        outBizType = groupNode?.bizType,
                        outBizNo = groupNode?.bizId,
                        nodeId = wrapper.nodeId,
                        targetCount = maxOf(wrapper.subNodeCount, targets.size),
                    ),
                )
            }
        }

        if (flatTargets.isNotEmpty()) {
            stages.add(
                0,
                RatingStage(
                    name = "全场",
                    targets = flatTargets,
                    outBizType = selfNode?.bizType,
                    outBizNo = selfNode?.bizId,
                    nodeId = selfNodeId,
                    targetCount = maxOf(pageTotalCount, flatTargets.size),
                ),
            )
        }

        if (stages.isEmpty()) {
            val direct = detailNode?.target
            if (direct?.isRenderable == true) {
                stages.add(RatingStage("评分", listOf(direct.copy(stageName = "评分"))))
            }
        }
        return RatingDetail(title, stages)
    }

    private fun parseGroupWrapper(reader: FastJsonReader): ParsedGroupWrapper? {
        var node: ParsedNodeInfo? = null
        var nodeId: Long? = null
        var subNodeCount = 0
        var hasSubNodes = false
        var subTargets: MutableList<RatingTarget>? = null

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "node" -> node = parseNodeInfo(reader)
                "nodeId" -> nodeId = reader.nextLongOrNull()
                "subNodeCount" -> subNodeCount = reader.nextInt(0)
                "subNodes" -> {
                    val list = ArrayList<RatingTarget>()
                    reader.readArrayOrNull {
                        hasSubNodes = true
                        collectTargetWrapper(reader, list)
                    }
                    subTargets = list
                }
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        return ParsedGroupWrapper(
            node = node,
            nodeId = nodeId,
            subNodeCount = subNodeCount,
            hasSubNodes = hasSubNodes,
            subTargets = subTargets ?: emptyList(),
        )
    }

    private fun collectTargetWrapper(reader: FastJsonReader, destination: MutableList<RatingTarget>) {
        var node: ParsedNodeInfo? = null
        var nodeId: Long? = null
        var nested: MutableList<RatingTarget>? = null

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "node" -> node = parseNodeInfo(reader)
                "nodeId" -> nodeId = reader.nextLongOrNull()
                "subNodes" -> {
                    val list = nested ?: ArrayList<RatingTarget>().also { nested = it }
                    reader.readArrayOrNull { collectTargetWrapper(reader, list) }
                }
                else -> reader.skipValue()
            }
        }
        if (!isObj) return
        val target = node?.target?.withWrapperNodeId(nodeId)
        if (target != null && target.isRenderable && (target.canScore || target.scoreCount > 0)) {
            destination.add(target)
        }
        nested?.let(destination::addAll)
    }

    fun stageRatingDetail(json: String): StageRatingDetail {
        val reader = FastJsonReader(json)
        var hasData = false
        var selfNode: ParsedNodeInfo? = null
        val rawTargets = ArrayList<RatingTarget>()

        reader.readObject { key ->
            if (key == "data") {
                hasData = reader.readObjectOrNull { dataKey ->
                    when (dataKey) {
                        "self" -> {
                            reader.readObjectOrNull { selfKey ->
                                if (selfKey == "node") selfNode = parseNodeInfo(reader)
                                else reader.skipValue()
                            }
                        }
                        "pageResult" -> {
                            reader.readObjectOrNull { prKey ->
                                if (prKey == "data") {
                                    reader.readArrayOrNull { collectTargetWrapper(reader, rawTargets) }
                                } else {
                                    reader.skipValue()
                                }
                            }
                        }
                        else -> reader.skipValue()
                    }
                }
            } else {
                reader.skipValue()
            }
        }
        if (!hasData) error("响应缺少 data")

        val title = selfNode?.name ?: "单局详情"
        val targets = deduplicateAndStampStage(rawTargets, title)
        return StageRatingDetail(
            title = title,
            description = selfNode?.description,
            imageUrl = selfNode?.imageUrl,
            targets = targets,
            groups = emptyList(),
        )
    }

    fun ratingGroups(json: String): List<RatingGroup> {
        val reader = FastJsonReader(json)
        val result = ArrayList<RatingGroup>()
        reader.readObject { key ->
            if (key == "data") {
                var index = 0
                reader.readArrayOrNull {
                    parseRatingGroup(reader, index)?.let(result::add)
                    index++
                }
            } else {
                reader.skipValue()
            }
        }
        return result
    }

    private fun parseRatingGroup(reader: FastJsonReader, index: Int): RatingGroup? {
        var groupId: Long? = null
        var id: Long? = null
        var groupName: String? = null
        var name: String? = null
        var rootNodeId: Long? = null
        var sort = index
        var childCount = 0
        var groupAttrLogo: String? = null
        var groupAttrTeamId: String? = null
        var attrLogo: String? = null
        var attrTeamId: String? = null

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "groupId" -> groupId = reader.nextLongOrNull()
                "id" -> id = reader.nextLongOrNull()
                "groupName" -> groupName = reader.nextNonBlankStringOrNull()
                "name" -> name = reader.nextNonBlankStringOrNull()
                "rootNodeId" -> rootNodeId = reader.nextLongOrNull()
                "sort" -> sort = reader.nextInt(index)
                "childCount" -> childCount = reader.nextInt(0)
                "groupAttributes" -> {
                    reader.readArrayOrNull {
                        var attrKey: String? = null
                        var attrVal: String? = null
                        reader.readObjectOrNull { k ->
                            when (k) {
                                "attributeKey" -> attrKey = reader.nextNonBlankStringOrNull()
                                "attributeValue" -> attrVal = reader.nextNonBlankStringOrNull()
                                else -> reader.skipValue()
                            }
                        }
                        if (attrKey == "logo" && groupAttrLogo == null) groupAttrLogo = attrVal
                        else if (attrKey == "teamId" && groupAttrTeamId == null) groupAttrTeamId = attrVal
                    }
                }
                "attributes" -> {
                    reader.readArrayOrNull {
                        var attrKey: String? = null
                        var firstVal: String? = null
                        reader.readObjectOrNull { k ->
                            when (k) {
                                "key" -> attrKey = reader.nextNonBlankStringOrNull()
                                "values" -> firstVal = readFirstNonBlankArrayString(reader)
                                else -> reader.skipValue()
                            }
                        }
                        if (attrKey == "logo" && attrLogo == null) attrLogo = firstVal
                        else if (attrKey == "teamId" && attrTeamId == null) attrTeamId = firstVal
                    }
                }
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        val resolvedRootNodeId = rootNodeId ?: return null
        return RatingGroup(
            id = groupId ?: id,
            name = groupName ?: name ?: "分组",
            rootNodeId = resolvedRootNodeId,
            sort = sort,
            logoUrl = HupuUrls.imageUrl(groupAttrLogo ?: attrLogo),
            teamId = groupAttrTeamId ?: attrTeamId,
            childCount = childCount,
        )
    }

    fun ratingGroupTargets(json: String, stageName: String): List<RatingTarget> {
        val reader = FastJsonReader(json)
        var hasData = false
        val rawTargets = ArrayList<RatingTarget>()
        reader.readObject { key ->
            if (key == "data") {
                hasData = reader.readObjectOrNull { dataKey ->
                    if (dataKey == "nodePageResult") {
                        reader.readObjectOrNull { nprKey ->
                            if (nprKey == "data") {
                                reader.readArrayOrNull { collectTargetWrapper(reader, rawTargets) }
                            } else {
                                reader.skipValue()
                            }
                        }
                    } else {
                        reader.skipValue()
                    }
                }
            } else {
                reader.skipValue()
            }
        }
        if (!hasData) error("响应缺少 data")
        return deduplicateAndStampStage(rawTargets, stageName)
    }

    private fun deduplicateAndStampStage(
        rawTargets: List<RatingTarget>,
        stageName: String,
    ): List<RatingTarget> {
        if (rawTargets.isEmpty()) return emptyList()
        val seen = HashSet<String>(rawTargets.size * 2)
        val result = ArrayList<RatingTarget>(rawTargets.size)
        for (target in rawTargets) {
            if (seen.add(target.key)) {
                result.add(target.copy(stageName = stageName))
            }
        }
        return result
    }

    fun comments(json: String): CommentPage {
        val reader = FastJsonReader(json)
        var hasData = false
        var comments: List<HupuComment> = emptyList()
        var commentCount: Int? = null
        var nextPublishTime: Long? = null
        var hasMore = false

        reader.readObject { key ->
            if (key == "data") {
                hasData = reader.readObjectOrNull { dataKey ->
                    when (dataKey) {
                        "comments" -> comments = parseCommentArray(reader, firstOnly = false)
                        "commentCount" -> commentCount = reader.nextIntOrNull()
                        "cursor" -> {
                            reader.readObjectOrNull { cursorKey ->
                                if (cursorKey == "publishTime") nextPublishTime = reader.nextLongOrNull()
                                else reader.skipValue()
                            }
                        }
                        "hasMore" -> hasMore = reader.nextBoolean(false)
                        else -> reader.skipValue()
                    }
                }
            } else {
                reader.skipValue()
            }
        }
        if (!hasData) error("响应缺少 data")
        return CommentPage(
            comments = comments,
            totalCount = commentCount ?: comments.size,
            nextPublishTime = nextPublishTime,
            hasMore = hasMore,
        )
    }

    fun hottestComments(json: String): List<HupuComment> {
        val reader = FastJsonReader(json)
        var comments: List<HupuComment> = emptyList()
        reader.readObject { key ->
            if (key == "data") {
                comments = parseCommentArray(reader, firstOnly = false)
            } else {
                reader.skipValue()
            }
        }
        return comments
    }

    private class ParsedInfoJson(
        val desc: String?,
        val type: String?,
        val auxiliaryPic: String?,
        val labels: List<String>,
        val arrayAttributes: Map<String, List<String>>,
    )

    private fun parseInfoJson(reader: FastJsonReader): ParsedInfoJson? {
        var desc: String? = null
        var type: String? = null
        var auxiliaryPic: String? = null
        var labels: List<String> = emptyList()
        var attributes: MutableMap<String, List<String>>? = null

        val isObj = reader.readObjectOrNull { key ->
            if (reader.peek() != '[') {
                reader.skipValue()
                return@readObjectOrNull
            }
            when (key) {
                "label" -> {
                    val labelTexts = ArrayList<String>(2)
                    val attrValues = ArrayList<String>(2)
                    reader.readArray {
                        if (reader.peek() == '{') {
                            var text: String? = null
                            reader.readObject { lk ->
                                if (lk == "text") text = reader.nextNonBlankStringOrNull()
                                else reader.skipValue()
                            }
                            text?.let(labelTexts::add)
                            // Preserve original arrayAttributes key presence for non-null elements.
                            attrValues.add("{}")
                        } else {
                            reader.nextScalarStringOrNull()?.let(attrValues::add)
                        }
                    }
                    labels = labelTexts
                    val map = attributes ?: LinkedHashMap<String, List<String>>().also { attributes = it }
                    map[key] = attrValues
                }
                else -> {
                    val values = ArrayList<String>(2)
                    var firstNonBlank: String? = null
                    var index = 0
                    reader.readArray {
                        val scalar = reader.nextScalarStringOrNull()
                        if (scalar != null) {
                            values.add(scalar)
                            if (index == 0) {
                                firstNonBlank = scalar.takeUnless { it.isBlank() || it == "null" }
                            }
                        }
                        index++
                    }
                    when (key) {
                        "desc" -> desc = firstNonBlank
                        "type" -> type = firstNonBlank
                        "auxiliaryPic" -> auxiliaryPic = firstNonBlank
                    }
                    val map = attributes ?: LinkedHashMap<String, List<String>>().also { attributes = it }
                    map[key] = values
                }
            }
        }
        if (!isObj) return null
        return ParsedInfoJson(
            desc = desc,
            type = type,
            auxiliaryPic = auxiliaryPic,
            labels = labels,
            arrayAttributes = attributes ?: emptyMap(),
        )
    }

    private fun parseNodeInfo(reader: FastJsonReader): ParsedNodeInfo? {
        var bizType: String? = null
        var bizId: String? = null
        var name: String? = null
        var nodeId: Long? = null
        var scoreItemNodeId: Long? = null
        var info: ParsedInfoJson? = null
        var imageUrls: List<String> = emptyList()
        var scoreAvg = 0.0
        var scorePersonCount: Int? = null
        var summedScorePersonCount = 0
        var directCommentCount = 0
        var summedCommentCount = 0
        var userScore = 0
        var canScore = false
        var canComment = false
        var hotComment: String? = null
        var scoreDistribution: Map<Int, Int>? = null
        var showScore = true
        var visible = true
        var deleted = false
        var finalStatus: String? = null
        var hotCommentPreviews: List<HupuComment> = emptyList()

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "bizType" -> bizType = reader.nextNonBlankStringOrNull()
                "bizId" -> bizId = reader.nextNonBlankStringOrNull()
                "name" -> name = reader.nextNonBlankStringOrNull()
                "nodeId" -> nodeId = reader.nextLongOrNull()
                "scoreItemNodeId" -> {
                    var idx = 0
                    reader.readArrayOrNull {
                        if (idx == 0) scoreItemNodeId = reader.nextLongOrNull()
                        else reader.skipValue()
                        idx++
                    }
                }
                "infoJson" -> info = parseInfoJson(reader)
                "image" -> imageUrls = readNonBlankStringArray(reader)
                "scoreAvg" -> scoreAvg = reader.nextDouble(0.0)
                "scorePersonCount" -> scorePersonCount = reader.nextIntOrNull()
                "summedScorePersonCount" -> summedScorePersonCount = reader.nextInt(0)
                "commentCount" -> directCommentCount = reader.nextInt(0)
                "summedCommentCount" -> summedCommentCount = reader.nextInt(0)
                "userScore" -> userScore = reader.nextInt(0)
                "canScore" -> canScore = reader.nextBoolean(false)
                "canComment" -> canComment = reader.nextBoolean(false)
                "hottestComments" -> hotComment = readFirstNonBlankArrayString(reader)
                "scoreDistribution" -> scoreDistribution = parseScoreDistribution(reader)
                "showScore" -> showScore = reader.nextBoolean(true)
                "visible" -> visible = reader.nextBoolean(true)
                "del" -> deleted = reader.nextInt(0) != 0
                "finalStatus" -> finalStatus = reader.nextNonBlankStringOrNull()
                "hotCommentModels" -> hotCommentPreviews = parseCommentArray(reader, firstOnly = false)
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null

        val target = if (bizType != null && bizId != null) {
            val labels = info?.labels.orEmpty()
            val description = info?.desc ?: labels.firstOrNull()
            val scoreCount = scorePersonCount ?: summedScorePersonCount
            val commentCount = maxOf(directCommentCount, summedCommentCount)
            RatingTarget(
                nodeId = nodeId ?: scoreItemNodeId,
                outBizType = bizType!!,
                outBizNo = bizId!!,
                name = name ?: "评分对象",
                description = description,
                stageName = null,
                labels = labels,
                imageUrl = imageUrls.firstOrNull(),
                scoreAverage = scoreAvg,
                scoreCount = scoreCount,
                commentCount = commentCount,
                userScore = userScore,
                canScore = canScore,
                canComment = canComment,
                hotComment = hotComment,
                scoreDistribution = scoreDistribution ?: EMPTY_SCORE_DISTRIBUTION,
                category = info?.type,
                imageUrls = imageUrls,
                directCommentCount = directCommentCount,
                showScore = showScore,
                visible = visible,
                deleted = deleted,
                finalStatus = finalStatus,
                infoAttributes = info?.arrayAttributes.orEmpty(),
                hotCommentPreviews = hotCommentPreviews,
                championImageUrl = info?.auxiliaryPic?.takeIf { bizType == "lol_item" },
            )
        } else {
            null
        }
        return ParsedNodeInfo(
            name = name,
            bizType = bizType,
            bizId = bizId,
            description = info?.desc,
            imageUrl = imageUrls.firstOrNull(),
            target = target,
        )
    }

    private fun RatingTarget.withWrapperNodeId(wrapperNodeId: Long?): RatingTarget =
        if (wrapperNodeId != null && wrapperNodeId != nodeId) copy(nodeId = wrapperNodeId) else this

    private fun parseScoreDistribution(reader: FastJsonReader): Map<Int, Int>? {
        var s2 = 0
        var s4 = 0
        var s6 = 0
        var s8 = 0
        var s10 = 0
        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "2" -> s2 = reader.nextInt(0)
                "4" -> s4 = reader.nextInt(0)
                "6" -> s6 = reader.nextInt(0)
                "8" -> s8 = reader.nextInt(0)
                "10" -> s10 = reader.nextInt(0)
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        if (s2 == 0 && s4 == 0 && s6 == 0 && s8 == 0 && s10 == 0) return EMPTY_SCORE_DISTRIBUTION
        return LinkedHashMap<Int, Int>(8).apply {
            put(2, s2)
            put(4, s4)
            put(6, s6)
            put(8, s8)
            put(10, s10)
        }
    }

    private fun parseCommentArray(reader: FastJsonReader, firstOnly: Boolean): List<HupuComment> {
        var list: MutableList<HupuComment>? = null
        var done = false
        reader.readArrayOrNull {
            if (done) {
                reader.skipValue()
            } else {
                val parsed = parseSingleComment(reader)
                if (parsed != null) {
                    val dest = list ?: ArrayList<HupuComment>(if (firstOnly) 1 else 16).also { list = it }
                    dest.add(parsed)
                    if (firstOnly) done = true
                }
            }
        }
        return list ?: emptyList()
    }

    private fun parseSingleComment(reader: FastJsonReader): HupuComment? {
        var id = ""
        var subjectId = ""
        var author: String? = null
        var avatarUrl: String? = null
        var content = ""
        var date = ""
        var location: String? = null
        var score = 0
        var lightCount = 0
        var descendantCount: Int? = null
        var subCommentCount = 0
        var previewReplies: List<HupuComment> = emptyList()
        var parentCommentId: String? = null
        var parentAuthor: String? = null
        var authorId: String? = null
        var badge: CommentBadge? = null
        var hasLight = false
        var publishTime: Long? = null
        var media: List<CommentMedia> = emptyList()
        var parentAuthorId: String? = null
        var parentContent: String? = null
        var parentCanSee: Boolean? = null
        var parentDeleted = false

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "commentId" -> id = reader.nextNonBlankStringOrNull().orEmpty()
                "subjectId" -> subjectId = reader.nextNonBlankStringOrNull().orEmpty()
                "commentUserName" -> author = reader.nextNonBlankStringOrNull()
                "commentUserHeadImg" -> avatarUrl = reader.nextNonBlankStringOrNull()
                "commentContent" -> content = cleanComment(reader.nextNonBlankStringOrNull().orEmpty())
                "commentDate" -> date = reader.nextNonBlankStringOrNull().orEmpty()
                "ipLocation" -> location = reader.nextNonBlankStringOrNull()
                "score" -> score = reader.nextInt(0)
                "lightCount" -> lightCount = reader.nextInt(0)
                "commentContentImages" -> media = parseCommentMedia(reader)
                "descendantCount" -> descendantCount = reader.nextIntOrNull()
                "subCommentCount" -> subCommentCount = reader.nextInt(0)
                "subCommentList" -> previewReplies = parseCommentArray(reader, firstOnly = true)
                "parentCommentId" -> parentCommentId = reader.nextNonBlankStringOrNull()?.takeUnless { it == "0" }
                "parentCommentUserName" -> parentAuthor = reader.nextNonBlankStringOrNull()
                "commentUserId" -> authorId = reader.nextNonBlankStringOrNull()
                "commentUserTakeBadge" -> badge = parseCommentBadge(reader)
                "hasLight" -> hasLight = reader.nextBoolean(false)
                "publishTime" -> publishTime = reader.nextLongOrNull()
                "parentCommentUserId" -> parentAuthorId = reader.nextNonBlankStringOrNull()
                "parentCommentContent" -> parentContent = reader.nextNonBlankStringOrNull()?.let(::cleanComment)
                "parentCommentCanSee" -> parentCanSee = reader.nextBooleanOrNull()
                "parentCommentDeleteFlag" -> parentDeleted = reader.nextBoolean(false)
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null

        val imageUrls = if (media.isEmpty()) {
            emptyList()
        } else {
            val urls = ArrayList<String>(media.size)
            for (item in media) {
                if (item.type.isNullOrBlank() || item.type == "IMAGE") {
                    urls.add(item.url)
                }
            }
            urls
        }

        return HupuComment(
            id = id,
            subjectId = subjectId,
            author = author ?: "虎扑用户",
            avatarUrl = avatarUrl,
            content = content,
            date = date,
            location = location,
            score = score,
            lightCount = lightCount,
            imageUrls = imageUrls,
            replyCount = descendantCount ?: subCommentCount,
            previewReplies = previewReplies,
            parentCommentId = parentCommentId,
            parentAuthor = parentAuthor,
            authorId = authorId,
            badge = badge,
            hasLight = hasLight,
            publishTime = publishTime,
            media = media,
            parentAuthorId = parentAuthorId,
            parentContent = parentContent,
            parentCanSee = parentCanSee,
            parentDeleted = parentDeleted,
        )
    }

    private fun parseCommentMedia(reader: FastJsonReader): List<CommentMedia> {
        var list: MutableList<CommentMedia>? = null
        reader.readArrayOrNull {
            var id1: String? = null
            var id2: String? = null
            var url1: String? = null
            var url2: String? = null
            var url3: String? = null
            var type1: String? = null
            var type2: String? = null
            var dur1: Int? = null
            var dur2: Int? = null
            var transcodeComplete: Boolean? = null
            var audioText: String? = null
            var audioConversionAvailable: Boolean? = null

            val isObj = reader.readObjectOrNull { key ->
                when (key) {
                    "commentContentId" -> id1 = reader.nextNonBlankStringOrNull()
                    "id" -> id2 = reader.nextNonBlankStringOrNull()
                    "commentContent" -> url1 = reader.nextNonBlankStringOrNull()
                    "content" -> url2 = reader.nextNonBlankStringOrNull()
                    "url" -> url3 = reader.nextNonBlankStringOrNull()
                    "commentContentType" -> type1 = reader.nextNonBlankStringOrNull()
                    "type" -> type2 = reader.nextNonBlankStringOrNull()
                    "durationInSec" -> dur1 = reader.nextIntOrNull()
                    "duration" -> dur2 = reader.nextIntOrNull()
                    "transcodeComplete" -> transcodeComplete = reader.nextBooleanOrNull()
                    "audioConvertToText" -> audioText = reader.nextNonBlankStringOrNull()
                    "audioConvertFeature" -> audioConversionAvailable = reader.nextBooleanOrNull()
                    else -> reader.skipValue()
                }
            }
            if (isObj) {
                val url = url1 ?: url2 ?: url3
                if (url != null) {
                    val dest = list ?: ArrayList<CommentMedia>(2).also { list = it }
                    dest.add(
                        CommentMedia(
                            id = id1 ?: id2,
                            url = url,
                            type = type1 ?: type2,
                            durationSeconds = dur1 ?: dur2,
                            transcodeComplete = transcodeComplete,
                            audioText = audioText,
                            audioConversionAvailable = audioConversionAvailable,
                        ),
                    )
                }
            }
        }
        return list ?: emptyList()
    }

    private fun parseCommentBadge(reader: FastJsonReader): CommentBadge? {
        var id: String? = null
        var name: String? = null
        var iconUrl: String? = null
        var bgUrl: String? = null
        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "badgeId" -> id = reader.nextNonBlankStringOrNull()
                "name" -> name = reader.nextNonBlankStringOrNull()
                "badgeIcon" -> iconUrl = reader.nextNonBlankStringOrNull()
                "badgeBgImg" -> bgUrl = reader.nextNonBlankStringOrNull()
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        if (id.isNullOrBlank() && name.isNullOrBlank() && iconUrl.isNullOrBlank() && bgUrl.isNullOrBlank()) {
            return null
        }
        return CommentBadge(
            id = id,
            name = name,
            iconUrl = iconUrl,
            backgroundImageUrl = bgUrl,
        )
    }

    private fun readFirstNonBlankArrayString(reader: FastJsonReader): String? {
        var first: String? = null
        var index = 0
        reader.readArrayOrNull {
            if (index == 0) first = reader.nextNonBlankStringOrNull()
            else reader.skipValue()
            index++
        }
        return first
    }

    private fun readNonBlankStringArray(reader: FastJsonReader): List<String> {
        var list: MutableList<String>? = null
        reader.readArrayOrNull {
            reader.nextNonBlankStringOrNull()?.let { value ->
                val dest = list ?: ArrayList<String>(2).also { list = it }
                dest.add(value)
            }
        }
        return list ?: emptyList()
    }

    private val RatingTarget.key: String get() = "$outBizType:$outBizNo"

    private val RatingTarget.isRenderable: Boolean
        get() = visible && !deleted && showScore && (finalStatus.isNullOrBlank() || finalStatus == "PASS")

    private fun formatTime(timeMillis: Long, timeZone: TimeZone): String = if (timeMillis <= 0L) {
        "待定"
    } else {
        FastTimeFormat.formatHHmm(timeMillis, timeZone)
    }

    internal fun cleanComment(content: String): String {
        val firstLt = content.indexOf('<')
        if (firstLt < 0) return content.trim()

        val len = content.length
        val sb = StringBuilder(len)
        var i = 0
        while (i < len) {
            val lt = content.indexOf('<', i)
            if (lt < 0) {
                sb.append(content, i, len)
                break
            }
            if (lt > i) sb.append(content, i, lt)
            val gt = content.indexOf('>', lt + 1)
            if (gt < 0) {
                sb.append(content, lt, len)
                break
            }
            if (gt == lt + 1) {
                // Empty "<>" does not match <[^>]+>.
                sb.append("<>")
                i = gt + 1
                continue
            }
            if (isBrTag(content, lt, gt)) {
                sb.append('\n')
            }
            i = gt + 1
        }
        return sb.toString().trim()
    }

    private fun isBrTag(content: String, lt: Int, gt: Int): Boolean {
        if (gt - lt < 3) return false
        val c1 = content[lt + 1]
        val c2 = content[lt + 2]
        if ((c1 != 'b' && c1 != 'B') || (c2 != 'r' && c2 != 'R')) return false
        var p = lt + 3
        while (p < gt && content[p].isWhitespace()) p++
        if (p < gt && content[p] == '/') p++
        return p == gt
    }
}
