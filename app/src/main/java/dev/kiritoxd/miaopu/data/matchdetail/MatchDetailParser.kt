package dev.kiritoxd.miaopu.data.matchdetail

import dev.kiritoxd.miaopu.data.FastJsonReader
import dev.kiritoxd.miaopu.data.FastTimeFormat
import dev.kiritoxd.miaopu.data.HupuUrls

internal object MatchDetailParser {
    private class BasicTeamInfo(val name: String, val logoUrl: String?)

    fun allScores(body: String): MatchAllScores {
        val reader = FastJsonReader(body)
        var success = false
        var status = 200
        var hasResult = false
        val basics = ArrayList<BasicTeamInfo?>(2)
        val scoreGroups = ArrayList<List<PlayerAllScore>>(2)

        reader.readObject { key ->
            when (key) {
                "success" -> success = reader.nextBoolean(false)
                "status" -> status = reader.nextInt(200)
                "result" -> {
                    hasResult = reader.readObjectOrNull { resultKey ->
                        when (resultKey) {
                            "memberBasicInfos" -> {
                                reader.readArrayOrNull {
                                    var name = ""
                                    var logo: String? = null
                                    val isObj = reader.readObjectOrNull { bk ->
                                        when (bk) {
                                            "memberName" -> name = reader.nextTextOrNull().orEmpty()
                                            "memberLogo" -> logo = HupuUrls.imageUrl(reader.nextTextOrNull())
                                            else -> reader.skipValue()
                                        }
                                    }
                                    basics.add(if (isObj) BasicTeamInfo(name, logo) else null)
                                }
                            }
                            "memberScoreInfos" -> {
                                reader.readArrayOrNull {
                                    val players = ArrayList<PlayerAllScore>(6)
                                    if (reader.peek() == '[') {
                                        collectScoreArray(reader, players)
                                    } else {
                                        reader.skipValue()
                                    }
                                    scoreGroups.add(players)
                                }
                            }
                            else -> reader.skipValue()
                        }
                    }
                }
                else -> reader.skipValue()
            }
        }
        check(success && status == 200) { "暂时无法读取比赛数据" }
        if (!hasResult) error("比赛数据暂未提供")

        val count = maxOf(basics.size, scoreGroups.size)
        val teams = ArrayList<ScoredTeam>(count)
        for (index in 0 until count) {
            val basic = basics.getOrNull(index)
            val players = scoreGroups.getOrNull(index) ?: emptyList()
            teams.add(ScoredTeam(basic?.name.orEmpty(), basic?.logoUrl, players))
        }
        return MatchAllScores(teams)
    }

    private fun collectScoreArray(reader: FastJsonReader, destination: MutableList<PlayerAllScore>) {
        reader.readArray {
            when (reader.peek()) {
                '[' -> collectScoreArray(reader, destination)
                '{' -> {
                    var name: String? = null
                    var avgScore: String? = null
                    var dayColor: String? = null
                    var nightColor: String? = null
                    reader.readObject { key ->
                        when (key) {
                            "memberName" -> name = reader.nextTextOrNull()
                            "memberAllAvgScore" -> avgScore = reader.nextTextOrNull()
                            "scoreDayColor" -> dayColor = reader.nextTextOrNull()
                            "scoreNightColor" -> nightColor = reader.nextTextOrNull()
                            else -> reader.skipValue()
                        }
                    }
                    name?.let {
                        destination.add(PlayerAllScore(it, avgScore ?: "—", dayColor, nightColor))
                    }
                }
                else -> reader.skipValue()
            }
        }
    }

    private class RawTeamScore(
        val hasHome: Boolean,
        val home: Boolean,
        val players: List<PlayerAllScore>,
    )

    fun playerScores(body: String): MatchAllScores {
        val reader = FastJsonReader(body)
        var code = 0
        var hasData = false
        val teamMetaNames = HashMap<String, String>(4)
        val teamMetaLogos = HashMap<String, String?>(4)
        val rawTeams = ArrayList<RawTeamScore>(2)

        reader.readObject { key ->
            when (key) {
                "code" -> code = reader.nextInt(0)
                "data" -> {
                    hasData = reader.readObjectOrNull { dataKey ->
                        when (dataKey) {
                            "matchInfo" -> {
                                reader.readObjectOrNull { mk ->
                                    if (mk.startsWith("team")) {
                                        if (mk.endsWith("_name")) {
                                            reader.nextTextOrNull()?.let { teamMetaNames[mk] = it }
                                        } else if (mk.endsWith("_logo")) {
                                            teamMetaLogos[mk] = HupuUrls.imageUrl(reader.nextTextOrNull())
                                        } else {
                                            reader.skipValue()
                                        }
                                    } else {
                                        reader.skipValue()
                                    }
                                }
                            }
                            "teamScoreInfo" -> {
                                reader.readArrayOrNull {
                                    var hasHome = false
                                    var home = false
                                    val players = ArrayList<PlayerAllScore>(6)
                                    val isObj = reader.readObjectOrNull { tk ->
                                        when (tk) {
                                            "home" -> {
                                                hasHome = true
                                                home = reader.nextBoolean(false)
                                            }
                                            "playerInfo" -> {
                                                reader.readArrayOrNull {
                                                    parsePlayerAllScore(reader)?.let(players::add)
                                                }
                                            }
                                            else -> reader.skipValue()
                                        }
                                    }
                                    if (isObj) {
                                        if (players.size > 1) {
                                            players.sortBy { p ->
                                                if (p.isSubstitute) Int.MAX_VALUE else p.position?.ordinal ?: Int.MAX_VALUE
                                            }
                                        }
                                        rawTeams.add(RawTeamScore(hasHome, home, players))
                                    }
                                }
                            }
                            else -> reader.skipValue()
                        }
                    }
                }
                else -> reader.skipValue()
            }
        }
        check(code == 1) { "暂时无法读取全场评分" }
        if (!hasData) return MatchAllScores(emptyList())

        val teams = ArrayList<ScoredTeam>(rawTeams.size)
        for (index in rawTeams.indices) {
            val team = rawTeams[index]
            val side = if (team.hasHome) {
                if (team.home) 1 else 2
            } else {
                index + 1
            }
            teams.add(
                ScoredTeam(
                    name = teamMetaNames["team${side}_name"].orEmpty(),
                    logoUrl = teamMetaLogos["team${side}_logo"],
                    players = team.players,
                ),
            )
        }
        return MatchAllScores(teams)
    }

    private fun parsePlayerAllScore(reader: FastJsonReader): PlayerAllScore? {
        var name: String? = null
        var rawScore: String? = null
        var rawLocation: String? = null
        var isSubstitution = false

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "playerName" -> name = reader.nextTextOrNull()
                "playerScore" -> rawScore = reader.nextTextOrNull()
                "playerLocation" -> rawLocation = reader.nextTextOrNull()
                "isSubstitution" -> isSubstitution = reader.nextBoolean(false)
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        val resolvedName = name ?: return null
        val score = rawScore?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 && it <= 10.0 }
        return PlayerAllScore(
            name = resolvedName,
            score = if (score != null) FastTimeFormat.formatOneDecimal(score) else "—",
            dayColor = null,
            nightColor = null,
            position = parsePlayerPosition(rawLocation),
            isSubstitute = isSubstitution,
        )
    }

    private fun parsePlayerPosition(code: String?): PlayerPosition? = when (code) {
        "TOP" -> PlayerPosition.TOP
        "JUN" -> PlayerPosition.JUN
        "MID" -> PlayerPosition.MID
        "BOT" -> PlayerPosition.BOT
        "SUP" -> PlayerPosition.SUP
        else -> null
    }

    private class ParsedHeadingCell(
        val showName: String?,
        val requestValue: String?,
        val logo: String?,
    )

    private class ParsedBodyRow(
        val memberPosition: String?,
        val cells: List<StatsCell?>,
    )

    private class ParsedStatBlock(
        val componentCode: String?,
        val defaultAnchor: Int?,
        val belongingCamp: String?,
        val headingMemberPosition: String?,
        val headingCells: List<ParsedHeadingCell>?,
        val bodyRows: List<ParsedBodyRow>?,
    )

    fun stats(body: String): MatchStats {
        val reader = FastJsonReader(body)
        var success = false
        var status = 200
        var hasResult = false
        var hasStats = false
        val blocks = ArrayList<ParsedStatBlock>(6)

        reader.readObject { key ->
            when (key) {
                "success" -> success = reader.nextBoolean(false)
                "status" -> status = reader.nextInt(200)
                "result" -> {
                    hasResult = reader.readObjectOrNull { resultKey ->
                        if (resultKey == "stats") {
                            hasStats = reader.readArrayOrNull {
                                parseStatBlock(reader)?.let(blocks::add)
                            }
                        } else {
                            reader.skipValue()
                        }
                    }
                }
                else -> reader.skipValue()
            }
        }
        check(success && status == 200) { "暂时无法读取比赛数据" }
        if (!hasResult) error("比赛数据暂未提供")
        if (!hasStats) error("比赛数据格式已变化")

        var mapBlock: ParsedStatBlock? = null
        val scores = HashMap<String?, String?>(4)
        val listBlocks = ArrayList<ParsedStatBlock>(2)

        for (block in blocks) {
            when (block.componentCode) {
                "bo_components" -> if (mapBlock == null) mapBlock = block
                "single_horizontal_display" -> {
                    block.bodyRows?.forEach { row ->
                        val cellText = row.cells.getOrNull(1)?.text?.takeUnless { it == "—" }
                        scores[row.memberPosition] = cellText
                    }
                }
                "list_display_components" -> listBlocks.add(block)
            }
        }

        val maps = ArrayList<StatsMap>()
        if (mapBlock != null) {
            val seenMapIds = HashSet<String>()
            mapBlock.headingCells?.forEach { cell ->
                val id = cell.requestValue
                if (id != null && seenMapIds.add(id)) {
                    maps.add(StatsMap(id, if (id == "0") "全场" else cell.showName ?: id))
                }
            }
        }
        val defaultMap = mapBlock?.defaultAnchor?.let { maps.getOrNull(it)?.id }

        val teams = ArrayList<StatsTeam>(listBlocks.size)
        for (block in listBlocks) {
            val headingCells = block.headingCells
            if (headingCells.isNullOrEmpty()) continue
            val columnCount = headingCells.size
            val columnNames = ArrayList<String>(columnCount)
            for (col in headingCells) {
                columnNames.add(col.showName ?: "—")
            }
            val rawRows = block.bodyRows
            val players = ArrayList<List<StatsCell>>(rawRows?.size ?: 0)
            if (rawRows != null) {
                for (row in rawRows) {
                    val aligned = ArrayList<StatsCell>(columnCount)
                    for (colIndex in 0 until columnCount) {
                        val cell = row.cells.getOrNull(colIndex)
                        aligned.add(cell ?: EMPTY_STATS_CELL)
                    }
                    players.add(aligned)
                }
            }
            val firstCol = headingCells[0]
            teams.add(
                StatsTeam(
                    name = firstCol.showName.orEmpty(),
                    logoUrl = HupuUrls.imageUrl(firstCol.logo),
                    score = scores[block.belongingCamp ?: block.headingMemberPosition],
                    columns = columnNames,
                    players = players,
                ),
            )
        }
        return MatchStats(maps, defaultMap, teams)
    }

    private fun parseStatBlock(reader: FastJsonReader): ParsedStatBlock? {
        var componentCode: String? = null
        var defaultAnchor: Int? = null
        var belongingCamp: String? = null
        var headingMemberPosition: String? = null
        var headingCells: MutableList<ParsedHeadingCell>? = null
        var bodyRows: MutableList<ParsedBodyRow>? = null

        val isObj = reader.readObjectOrNull { key ->
            when (key) {
                "componentCode" -> componentCode = reader.nextTextOrNull()
                "defaultAnchor" -> defaultAnchor = reader.nextIntOrNull()
                "belongingCamp" -> belongingCamp = reader.nextTextOrNull()
                "headingInfo" -> {
                    val cells = ArrayList<ParsedHeadingCell>(8)
                    val hasHeading = reader.readObjectOrNull { hk ->
                        when (hk) {
                            "memberPosition" -> headingMemberPosition = reader.nextTextOrNull()
                            "tableDataInfo" -> {
                                reader.readArrayOrNull {
                                    var showName: String? = null
                                    var requestValue: String? = null
                                    var logo: String? = null
                                    val cellObj = reader.readObjectOrNull { ck ->
                                        when (ck) {
                                            "showName" -> showName = reader.nextTextOrNull()
                                            "requestValue" -> requestValue = reader.nextTextOrNull()
                                            "logo" -> logo = reader.nextTextOrNull()
                                            else -> reader.skipValue()
                                        }
                                    }
                                    if (cellObj) cells.add(ParsedHeadingCell(showName, requestValue, logo))
                                }
                            }
                            else -> reader.skipValue()
                        }
                    }
                    if (hasHeading) headingCells = cells
                }
                "bodyInfo" -> {
                    val rows = ArrayList<ParsedBodyRow>(6)
                    reader.readArrayOrNull {
                        var memberPosition: String? = null
                        val cells = ArrayList<StatsCell?>(8)
                        val rowObj = reader.readObjectOrNull { rk ->
                            when (rk) {
                                "memberPosition" -> memberPosition = reader.nextTextOrNull()
                                "bodyDataInfo" -> {
                                    reader.readArrayOrNull {
                                        var showName: String? = null
                                        var logo: String? = null
                                        val cellObj = reader.readObjectOrNull { ck ->
                                            when (ck) {
                                                "showName" -> showName = reader.nextTextOrNull()
                                                "logo" -> logo = reader.nextTextOrNull()
                                                else -> reader.skipValue()
                                            }
                                        }
                                        cells.add(if (cellObj) StatsCell(showName ?: "—", logo) else null)
                                    }
                                }
                                else -> reader.skipValue()
                            }
                        }
                        if (rowObj) rows.add(ParsedBodyRow(memberPosition, cells))
                    }
                    bodyRows = rows
                }
                else -> reader.skipValue()
            }
        }
        if (!isObj) return null
        return ParsedStatBlock(
            componentCode = componentCode,
            defaultAnchor = defaultAnchor,
            belongingCamp = belongingCamp,
            headingMemberPosition = headingMemberPosition,
            headingCells = headingCells,
            bodyRows = bodyRows,
        )
    }

    private val EMPTY_STATS_CELL = StatsCell("—", null)
}
