package com.footballai.app.v2.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/**
 * DTOs for the football-ai-data v2 contract (see DATA_CONTRACT.md in
 * football-ai-data). Only the fields the app consumes are declared; the
 * parser ignores everything else.
 *
 * Slice 3 added the per-match `details` and the `history.json` DTOs, so the
 * match page and the prediction wiring can read them.
 */

/**
 * FotMob is inconsistent about team ids: league payloads carry them as JSON
 * numbers, some fixture lists as strings. Both decode to the same String.
 */
object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        val element = jsonDecoder.decodeJsonElement()
        return if (element is JsonPrimitive) element.content else element.toString()
    }
}

@Serializable
data class V2TeamDto(
    @Serializable(with = FlexibleStringSerializer::class) val teamId: String,
    val name: String,
    val shortName: String? = null,
    /**
     * Persian display name from [V2TeamNames]. NOT part of the JSON — the
     * repository fills it in right after decoding, so seed reads, cache
     * reads and fetch validation all carry it uniformly.
     */
    @Transient val nameFa: String? = null,
) {
    val displayName: String get() = nameFa ?: shortName?.takeIf { it.isNotBlank() } ?: name
}

@Serializable
data class V2FixtureDto(
    val id: Long,
    val kickoffUtc: String,
    val status: String,
    val round: String? = null,
    val home: V2TeamDto,
    val away: V2TeamDto,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val minute: String? = null,
)

@Serializable
data class V2LeagueInfoDto(
    val slug: String,
    val fotmobId: Int = 0,
    val name: String = "",
    val country: String = "",
    val season: String = "",
)

@Serializable
data class V2WindowDto(val from: String = "", val to: String = "")

@Serializable
data class V2FeaturesDto(
    val xg: Boolean = false,
    val availability: Boolean = false,
    val lineups: Boolean = false,
    val formationsPublished: Boolean = false,
)

@Serializable
data class V2TableRowDto(
    val position: Int,
    @Serializable(with = FlexibleStringSerializer::class) val teamId: String,
    val name: String,
    val played: Int = 0,
    val won: Int = 0,
    val drawn: Int = 0,
    val lost: Int = 0,
    val goalsFor: Int = 0,
    val goalsAgainst: Int = 0,
    val goalDifference: Int = 0,
    val points: Int = 0,
    /** Persian display name from [V2TeamNames]; filled in after decoding, not JSON. */
    @Transient val nameFa: String? = null,
)

@Serializable
data class V2BundleDto(
    val contractVersion: Int = 2,
    val league: V2LeagueInfoDto,
    val generatedAt: String,
    val window: V2WindowDto? = null,
    val features: V2FeaturesDto? = null,
    val fixtures: List<V2FixtureDto> = emptyList(),
    val table: List<V2TableRowDto> = emptyList(),
    /** Per-match detail keyed by match id as a string. */
    val details: Map<String, V2MatchDetailDto> = emptyMap(),
)

/** One player in a lineup. `shirtNumber` is a string in the real feed. */
@Serializable
data class V2PlayerDto(
    @Serializable(with = FlexibleStringSerializer::class) val playerId: String = "",
    val name: String,
    @Serializable(with = FlexibleStringSerializer::class) val shirtNumber: String = "",
    /** 0 GK, 1 DEF, 2 MID, 3 FWD. Null when the feed publishes no position
     *  (seen on some substitutes); callers fall back to 3. */
    val positionId: Int? = null,
)

@Serializable
data class V2TeamLineupDto(
    val formation: String? = null,
    val formationSource: String? = null,
    val coach: String? = null,
    val starters: List<V2PlayerDto> = emptyList(),
    val substitutes: List<V2PlayerDto>? = null,
)

@Serializable
data class V2LineupsDto(
    val home: V2TeamLineupDto? = null,
    val away: V2TeamLineupDto? = null,
)

@Serializable
data class V2UnavailablePlayerDto(
    @Serializable(with = FlexibleStringSerializer::class) val playerId: String = "",
    val name: String,
    val reason: String? = null,
)

@Serializable
data class V2UnavailableListsDto(
    val home: List<V2UnavailablePlayerDto> = emptyList(),
    val away: List<V2UnavailablePlayerDto> = emptyList(),
)

@Serializable
data class V2EventDto(
    /**
     * The feed writes stoppage-time minutes as strings ("45+3", "90+2"),
     * plain minutes as numbers. Both decode to their text form; the value
     * is only ever displayed, never computed on.
     */
    @Serializable(with = FlexibleStringSerializer::class) val minute: String = "0",
    val type: String = "",
    val team: String = "",
    val player: String? = null,
    val assist: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
)

@Serializable
data class V2MatchDetailDto(
    val matchId: Long = 0,
    val homeXg: Double? = null,
    val awayXg: Double? = null,
    val lineups: V2LineupsDto? = null,
    val unavailable: V2UnavailableListsDto? = null,
    val events: List<V2EventDto> = emptyList(),
)

/** One played match of the season, as the engine rates teams from it. */
@Serializable
data class V2HistoryMatchDto(
    val id: Long = 0,
    val date: String = "",
    val kickoffUtc: String,
    val season: String = "",
    val home: V2TeamDto,
    val away: V2TeamDto,
    val homeGoals: Int,
    val awayGoals: Int,
    val homeXg: Double? = null,
    val awayXg: Double? = null,
)

@Serializable
data class V2HistoryDto(
    val contractVersion: Int = 2,
    val league: V2LeagueInfoDto,
    val generatedAt: String,
    val matches: List<V2HistoryMatchDto> = emptyList(),
)

@Serializable
data class V2LiveMatchDto(
    val id: Long,
    val leagueSlug: String,
    val kickoffUtc: String,
    val status: String,
    val minute: String? = null,
    val home: V2TeamDto,
    val away: V2TeamDto,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
)

@Serializable
data class V2LiveDto(
    val contractVersion: Int = 2,
    val generatedAt: String,
    val matches: List<V2LiveMatchDto> = emptyList(),
)
