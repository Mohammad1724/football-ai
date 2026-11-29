package com.footballai.app.v2.data

import com.footballai.app.v2.V2Dates
import com.footballai.app.v2.V2League
import com.footballai.engine.calibration.CalibrationModel
import com.footballai.engine.confidence.ConfidenceLevel
import com.footballai.engine.confidence.EvidenceGap
import com.footballai.engine.model.CompetitionProfile
import com.footballai.engine.model.LeagueBaseline
import com.footballai.engine.model.MatchOutcome
import com.footballai.engine.model.PreMatchInput
import com.footballai.engine.model.PredictionResult
import com.footballai.engine.prediction.MatchPredictionEngine
import com.footballai.engine.quality.DataQualityAssessor
import com.footballai.engine.quality.QualityInputs
import com.footballai.engine.ratings.DixonColesConfig
import com.footballai.engine.ratings.RatingBook
import com.footballai.engine.ratings.RatingBookConfig
import com.footballai.engine.ratings.RatingMatch

/**
 * Slice 3: real pre-kickoff forecasts, computed once per data load from the
 * FotMob mirror (bundle + history.json) through the untouched :engine.
 *
 * FREEZE RULE (spec step 5): the forecast shown on the match page is the one
 * computed here at load/sync time. It is never recomputed from live data and
 * never changes after kickoff. The final recompute — once, with the official
 * lineups, about an hour before kickoff — belongs to a later slice; until
 * then this slice computes from history only.
 *
 * Anti-leakage: every fixture is evaluated at asOf = kickoff − 1ms, so its
 * own result (present in history.json for finished fixtures) never enters
 * its own fit or Elo replay.
 *
 * NOT applied in this slice (documented, not silently dropped):
 * - The injuries/suspensions adjustment: AvailabilityImpact needs each
 *   unavailable player's share of season minutes, and the v2 contract
 *   carries names only. The reasons page still lists the names.
 * - The confirmed-lineup adjustment: LineupImpact needs goals-by-player
 *   history, which v2 does not carry.
 * - Market alignment: v2 carries no odds. On-device calibration: NONE.
 */
class V2PredictionEngine {

    private val engine = MatchPredictionEngine()

    fun analysesFor(
        league: V2League,
        bundle: V2BundleDto,
        history: V2HistoryDto,
        nowEpochMs: Long,
    ): Map<Long, V2MatchAnalysis> {
        val hasXg = bundle.features?.xg == true
        val book = RatingBook(
            RatingBookConfig(
                dixonColes = DixonColesConfig(
                    xgBlendWeight = if (hasXg) PRODUCTION_XG_BLEND_WEIGHT else 0.0,
                ),
            ),
        )
        // A second, goals-only book exists only to measure the XG_BLEND factor
        // honestly (re-run the forecast with the xG book swapped out).
        val goalsOnlyBook = if (hasXg) {
            RatingBook(RatingBookConfig(dixonColes = DixonColesConfig(xgBlendWeight = 0.0)))
        } else {
            null
        }
        val ratingMatches = history.matches.mapNotNull { it.toRatingMatch() }
        book.addAll(league.slug, ratingMatches)
        goalsOnlyBook?.addAll(league.slug, ratingMatches)

        val out = LinkedHashMap<Long, V2MatchAnalysis>()
        for (fixture in bundle.fixtures) {
            val analysis = predictOne(
                league = league,
                bundle = bundle,
                history = history,
                book = book,
                goalsOnlyBook = goalsOnlyBook,
                fixture = fixture,
                nowEpochMs = nowEpochMs,
            ) ?: continue
            out[fixture.id] = analysis
        }
        return out
    }

    private fun predictOne(
        league: V2League,
        bundle: V2BundleDto,
        history: V2HistoryDto,
        book: RatingBook,
        goalsOnlyBook: RatingBook?,
        fixture: V2FixtureDto,
        nowEpochMs: Long,
    ): V2MatchAnalysis? {
        val kickoffMs = V2Dates.parseInstant(fixture.kickoffUtc)?.toEpochMilli() ?: return null
        val asOf = kickoffMs - 1
        val homeId = fixture.home.teamId
        val awayId = fixture.away.teamId
        val detail = bundle.details[fixture.id.toString()]

        val (homeStrength, awayStrength) = book.strengths(league.slug, homeId, awayId, asOf)
        val baseline = book.baseline(league.slug, asOf)
        val fit = book.fit(league.slug, asOf)
        val adjustments = book.adjustments(league.slug, homeId, awayId, asOf)
        val competitionHistory = history.matches.count {
            (V2Dates.parseInstant(it.kickoffUtc)?.toEpochMilli() ?: Long.MAX_VALUE) <= asOf
        }

        val quality = DataQualityAssessor.assess(
            QualityInputs(
                competitionHistoricalMatches = competitionHistory,
                homeMatchesUsed = homeStrength.matchesUsed,
                awayMatchesUsed = awayStrength.matchesUsed,
                hasLineups = detail?.lineups?.home?.starters?.isNotEmpty() == true,
                hasInjuries = detail?.unavailable != null,
                hasOdds = false,
                hasLiveStatistics = false,
                hasExpectedGoalsData = bundle.features?.xg == true,
                hasStandings = bundle.table.isNotEmpty(),
                leagueBaselineIsFallback = baseline == LeagueBaseline.FALLBACK,
                isLive = false,
            ),
        )
        val freshnessMinutes = bundle.generatedAt
            .let { V2Dates.parseInstant(it)?.toEpochMilli() }
            ?.let { ((nowEpochMs - it) / 60_000L).coerceAtLeast(0L) }

        val input = PreMatchInput(
            home = homeStrength,
            away = awayStrength,
            baseline = baseline,
            adjustments = adjustments,
            eloBlendWeight = ELO_BLEND_WEIGHT,
            dixonColesRho = fit?.rho,
            quality = quality,
            asOfEpochMs = asOf,
            modelVersion = MODEL_VERSION,
            fittedMatches = fit?.matchesUsed ?: 0,
            competition = CompetitionProfile.DEFAULT,
            calibration = CalibrationModel.NONE,
            dataFreshnessMinutes = freshnessMinutes,
        )
        val result = engine.predictPreMatch(input)
        val predictedOutcome = when {
            result.markets.homeWin >= result.markets.draw && result.markets.homeWin >= result.markets.awayWin -> MatchOutcome.HOME_WIN
            result.markets.awayWin >= result.markets.draw -> MatchOutcome.AWAY_WIN
            else -> MatchOutcome.DRAW
        }
        val actualOutcome = if (fixture.status == "finished" && fixture.homeScore != null && fixture.awayScore != null) {
            when {
                fixture.homeScore > fixture.awayScore -> MatchOutcome.HOME_WIN
                fixture.homeScore < fixture.awayScore -> MatchOutcome.AWAY_WIN
                else -> MatchOutcome.DRAW
            }
        } else {
            null
        }

        val factors = measureFactors(
            input = input,
            baseResult = result,
            book = book,
            goalsOnlyBook = goalsOnlyBook,
            leagueSlug = league.slug,
            homeId = homeId,
            awayId = awayId,
            asOf = asOf,
        )

        val homeForm5 = buildForm(homeId, history, asOf, 5)
        val awayForm5 = buildForm(awayId, history, asOf, 5)
        val homeForm10 = buildForm(homeId, history, asOf, 10)
        val awayForm10 = buildForm(awayId, history, asOf, 10)
        val h2h = buildH2h(homeId, awayId, history, asOf)

        val lowConfidence = result.confidence.level == ConfidenceLevel.LOW ||
            result.confidence.level == ConfidenceLevel.INSUFFICIENT
        val lowConfidenceReason = if (lowConfidence) {
            result.confidence.gaps.firstOrNull()?.let { gapReason(it) }
        } else {
            null
        }

        return V2MatchAnalysis(
            league = league,
            fixture = fixture,
            detail = detail,
            tableRows = bundle.table,
            prediction = V2MatchPrediction(
                matchId = fixture.id,
                leagueSlug = league.slug,
                result = result,
                predictedOutcome = predictedOutcome,
                verdictCorrect = actualOutcome?.let { it == predictedOutcome },
                lowConfidence = lowConfidence,
                lowConfidenceReason = lowConfidenceReason,
            ),
            homeForm5 = homeForm5,
            awayForm5 = awayForm5,
            homeForm10 = homeForm10,
            awayForm10 = awayForm10,
            h2h = h2h,
            factors = factors,
            factorsHome = factors.count { it.side == V2FactorSide.HOME },
            factorsAway = factors.count { it.side == V2FactorSide.AWAY },
            factorsNeutral = factors.count { it.side == V2FactorSide.NEUTRAL },
            biggestFactor = factors.maxByOrNull { kotlin.math.abs(it.deltaHomeWinPct) },
        )
    }

    /**
     * Honest counterfactuals: re-run the engine with one input neutralised
     * and take the home-win probability delta in percentage points. No
     * invented narrative — every bar on the reasons page is one of these.
     */
    private fun measureFactors(
        input: PreMatchInput,
        baseResult: PredictionResult,
        book: RatingBook,
        goalsOnlyBook: RatingBook?,
        leagueSlug: String,
        homeId: String,
        awayId: String,
        asOf: Long,
    ): List<V2FactorImpact> {
        val baseHomeWin = baseResult.markets.homeWin
        fun delta(result: PredictionResult): Double =
            (result.markets.homeWin - baseHomeWin) * 100.0

        val out = ArrayList<V2FactorImpact>()

        // Attack/defence strengths at league average.
        out += factor(
            id = V2FactorId.ATTACK_DEFENCE,
            labelFa = "قدرت حمله و دفاع",
            delta = delta(
                engine.predictPreMatch(
                    input.copy(
                        home = input.home.copy(attack = 1.0, defence = 1.0),
                        away = input.away.copy(attack = 1.0, defence = 1.0),
                    ),
                ),
            ),
        )
        // Elo tilt off.
        out += factor(
            id = V2FactorId.ELO,
            labelFa = "اختلاف Elo",
            delta = delta(engine.predictPreMatch(input.copy(eloBlendWeight = 0.0))),
        )
        // Home advantage off (both teams score at the league's average rate).
        val avgGoals = (input.baseline.averageHomeGoals + input.baseline.averageAwayGoals) / 2.0
        out += factor(
            id = V2FactorId.HOME_ADVANTAGE,
            labelFa = "مزیت میزبانی",
            delta = delta(
                engine.predictPreMatch(
                    input.copy(
                        baseline = input.baseline.copy(
                            averageHomeGoals = avgGoals,
                            averageAwayGoals = avgGoals,
                        ),
                    ),
                ),
            ),
        )
        // Each context adjustment (recent form, venue form, congestion) off.
        input.adjustments.forEachIndexed { index, adjustment ->
            val remaining = input.adjustments.filterIndexed { i, _ -> i != index }
            val factorId = when (adjustment.label) {
                com.footballai.engine.model.LambdaAdjustmentLabel.RECENT_FORM -> V2FactorId.RECENT_FORM
                com.footballai.engine.model.LambdaAdjustmentLabel.VENUE -> V2FactorId.VENUE_FORM
                com.footballai.engine.model.LambdaAdjustmentLabel.FIXTURE_CONGESTION -> V2FactorId.CONGESTION
                else -> null
            }
            if (factorId != null) {
                out += factor(
                    id = factorId,
                    labelFa = when (factorId) {
                        V2FactorId.RECENT_FORM -> "فرم اخیر"
                        V2FactorId.VENUE_FORM -> "رکورد خانگی / خارج از خانه"
                        V2FactorId.CONGESTION -> "تراکم بازی‌ها"
                        else -> adjustment.label.name
                    },
                    delta = delta(engine.predictPreMatch(input.copy(adjustments = remaining))),
                )
            }
        }
        // xG blend off (goals-only book's strengths/baseline/fit).
        if (goalsOnlyBook != null) {
            val (gHome, gAway) = goalsOnlyBook.strengths(leagueSlug, homeId, awayId, asOf)
            val gBaseline = goalsOnlyBook.baseline(leagueSlug, asOf)
            val gFit = goalsOnlyBook.fit(leagueSlug, asOf)
            out += factor(
                id = V2FactorId.XG_BLEND,
                labelFa = "روند xG",
                delta = delta(
                    engine.predictPreMatch(
                        input.copy(
                            home = gHome,
                            away = gAway,
                            baseline = gBaseline,
                            dixonColesRho = gFit?.rho,
                            fittedMatches = gFit?.matchesUsed ?: 0,
                        ),
                    ),
                ),
            )
        }
        return out.sortedByDescending { kotlin.math.abs(it.deltaHomeWinPct) }
    }

    private fun factor(id: V2FactorId, labelFa: String, delta: Double): V2FactorImpact {
        val side = when {
            delta > NEUTRAL_THRESHOLD_PP -> V2FactorSide.HOME
            delta < -NEUTRAL_THRESHOLD_PP -> V2FactorSide.AWAY
            else -> V2FactorSide.NEUTRAL
        }
        return V2FactorImpact(id = id, labelFa = labelFa, deltaHomeWinPct = delta, side = side)
    }

    private fun gapReason(gap: EvidenceGap): String = when (gap) {
        EvidenceGap.NO_COMPETITION_HISTORY -> "برای این رقابت سابقه‌ی کافی در داده‌ها نیست"
        EvidenceGap.SMALL_COMPETITION_SAMPLE -> "سابقه‌ی این رقابت هنوز کم است"
        EvidenceGap.SMALL_TEAM_SAMPLE -> "یکی از دو تیم سابقه‌ی کافی در این رقابت ندارد"
        EvidenceGap.NOT_CALIBRATED -> "مدل هنوز روی این داده‌ها کالیبره نشده است"
        EvidenceGap.CALIBRATION_ERROR_HIGH -> "خطای کالیبراسیون بالاست"
        EvidenceGap.SMALL_CALIBRATION_SAMPLE -> "نمونه‌ی کالیبراسیون کم است"
        EvidenceGap.STALE_DATA -> "داده‌ها قدیمی‌اند"
        EvidenceGap.UNKNOWN_FRESHNESS -> "تازگی داده‌ها مشخص نیست"
        EvidenceGap.PARTIAL_DATA -> "بخشی از داده‌ها در دسترس نیست"
        EvidenceGap.EXTREME_UNCERTAINTY -> "سه نتیجه‌ی ممکن خیلی به هم نزدیک‌اند"
        EvidenceGap.UNSUPPORTED_COMPETITION -> "این رقابت خارج از پوشش مدل است"
        EvidenceGap.INVALID_PROBABILITIES -> "احتمال‌ها معتبر نیستند"
    }

    /** Last [n] matches of one team before [asOf], newest first. */
    private fun buildForm(teamId: String, history: V2HistoryDto, asOf: Long, n: Int): V2TeamForm {
        val entries = history.matches
            .filter { match ->
                val kickoff = V2Dates.parseInstant(match.kickoffUtc)?.toEpochMilli() ?: return@filter false
                kickoff <= asOf && (match.home.teamId == teamId || match.away.teamId == teamId)
            }
            .sortedByDescending { V2Dates.parseInstant(it.kickoffUtc)?.toEpochMilli() ?: 0L }
            .take(n)
            .map { match ->
                val isHome = match.home.teamId == teamId
                val goalsFor = if (isHome) match.homeGoals else match.awayGoals
                val goalsAgainst = if (isHome) match.awayGoals else match.homeGoals
                V2FormEntry(
                    opponentName = if (isHome) match.away.displayName else match.home.displayName,
                    goalsFor = goalsFor,
                    goalsAgainst = goalsAgainst,
                    result = when {
                        goalsFor > goalsAgainst -> 'W'
                        goalsFor < goalsAgainst -> 'L'
                        else -> 'D'
                    },
                    wasHome = isHome,
                    date = match.date,
                )
            }
        val xgFor = history.matches
            .filter { match ->
                val kickoff = V2Dates.parseInstant(match.kickoffUtc)?.toEpochMilli() ?: return@filter false
                kickoff <= asOf && (match.home.teamId == teamId || match.away.teamId == teamId)
            }
            .sortedByDescending { V2Dates.parseInstant(it.kickoffUtc)?.toEpochMilli() ?: 0L }
            .take(n)
            .mapNotNull { match ->
                if (match.home.teamId == teamId) match.homeXg else match.awayXg
            }
        val xgAgainst = history.matches
            .filter { match ->
                val kickoff = V2Dates.parseInstant(match.kickoffUtc)?.toEpochMilli() ?: return@filter false
                kickoff <= asOf && (match.home.teamId == teamId || match.away.teamId == teamId)
            }
            .sortedByDescending { V2Dates.parseInstant(it.kickoffUtc)?.toEpochMilli() ?: 0L }
            .take(n)
            .mapNotNull { match ->
                if (match.home.teamId == teamId) match.awayXg else match.homeXg
            }
        val count = entries.size.coerceAtLeast(1)
        return V2TeamForm(
            matches = entries,
            wins = entries.count { it.result == 'W' },
            draws = entries.count { it.result == 'D' },
            losses = entries.count { it.result == 'L' },
            avgGoalsFor = entries.sumOf { it.goalsFor }.toDouble() / count,
            avgGoalsAgainst = entries.sumOf { it.goalsAgainst }.toDouble() / count,
            avgXgFor = if (xgFor.size >= 3) xgFor.average() else null,
            avgXgAgainst = if (xgAgainst.size >= 3) xgAgainst.average() else null,
            homeWins = entries.count { it.wasHome && it.result == 'W' },
            homeDraws = entries.count { it.wasHome && it.result == 'D' },
            homeLosses = entries.count { it.wasHome && it.result == 'L' },
            awayWins = entries.count { !it.wasHome && it.result == 'W' },
            awayDraws = entries.count { !it.wasHome && it.result == 'D' },
            awayLosses = entries.count { !it.wasHome && it.result == 'L' },
            cleanSheets = entries.count { it.goalsAgainst == 0 },
            btts = entries.count { it.goalsFor > 0 && it.goalsAgainst > 0 },
        )
    }

    /** Past meetings of the two teams, newest first — display only. */
    private fun buildH2h(
        homeId: String,
        awayId: String,
        history: V2HistoryDto,
        asOf: Long,
    ): List<V2H2hEntry> = history.matches
        .filter { match ->
            val kickoff = V2Dates.parseInstant(match.kickoffUtc)?.toEpochMilli() ?: return@filter false
            kickoff <= asOf &&
                ((match.home.teamId == homeId && match.away.teamId == awayId) ||
                    (match.home.teamId == awayId && match.away.teamId == homeId))
        }
        .sortedByDescending { V2Dates.parseInstant(it.kickoffUtc)?.toEpochMilli() ?: 0L }
        .take(10)
        .map {
            V2H2hEntry(
                date = it.date,
                homeName = it.home.displayName,
                awayName = it.away.displayName,
                homeGoals = it.homeGoals,
                awayGoals = it.awayGoals,
            )
        }

    private fun V2HistoryMatchDto.toRatingMatch(): RatingMatch? {
        val kickoffMs = V2Dates.parseInstant(kickoffUtc)?.toEpochMilli() ?: return null
        return RatingMatch(
            homeTeamId = home.teamId,
            awayTeamId = away.teamId,
            homeGoals = homeGoals,
            awayGoals = awayGoals,
            kickoffEpochMs = kickoffMs,
            homeXg = homeXg,
            awayXg = awayXg,
        )
    }

    companion object {
        /** Production constants, same as the old app's PredictionRepository. */
        const val PRODUCTION_XG_BLEND_WEIGHT = 0.7
        const val ELO_BLEND_WEIGHT = 0.15
        const val MODEL_VERSION = "football-ai/engine-1.9.0"

        /** Below this home-win delta a factor reads as neutral on the reasons page. */
        const val NEUTRAL_THRESHOLD_PP = 0.5
    }
}

enum class V2FactorId {
    ATTACK_DEFENCE, ELO, HOME_ADVANTAGE, RECENT_FORM, VENUE_FORM, CONGESTION, XG_BLEND
}

enum class V2FactorSide { HOME, AWAY, NEUTRAL }

data class V2FactorImpact(
    val id: V2FactorId,
    val labelFa: String,
    /** Signed change in home-win probability (percentage points) when the factor is removed. */
    val deltaHomeWinPct: Double,
    val side: V2FactorSide,
)

data class V2FormEntry(
    val opponentName: String,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val result: Char,
    val wasHome: Boolean,
    val date: String,
)

data class V2TeamForm(
    val matches: List<V2FormEntry>,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val avgGoalsFor: Double,
    val avgGoalsAgainst: Double,
    /** Null when fewer than 3 of the matches carry xG. */
    val avgXgFor: Double?,
    val avgXgAgainst: Double?,
    val homeWins: Int,
    val homeDraws: Int,
    val homeLosses: Int,
    val awayWins: Int,
    val awayDraws: Int,
    val awayLosses: Int,
    val cleanSheets: Int,
    val btts: Int,
)

data class V2H2hEntry(
    val date: String,
    val homeName: String,
    val awayName: String,
    val homeGoals: Int,
    val awayGoals: Int,
)

data class V2MatchPrediction(
    val matchId: Long,
    val leagueSlug: String,
    val result: PredictionResult,
    val predictedOutcome: MatchOutcome,
    /** Null for upcoming matches; true/false for finished ones. */
    val verdictCorrect: Boolean?,
    val lowConfidence: Boolean,
    val lowConfidenceReason: String?,
)

/** Everything the match page needs for one fixture. */
data class V2MatchAnalysis(
    val league: V2League,
    val fixture: V2FixtureDto,
    val detail: V2MatchDetailDto?,
    /** The league table from the bundle this analysis was built from. */
    val tableRows: List<V2TableRowDto>,
    val prediction: V2MatchPrediction,
    val homeForm5: V2TeamForm,
    val awayForm5: V2TeamForm,
    val homeForm10: V2TeamForm,
    val awayForm10: V2TeamForm,
    val h2h: List<V2H2hEntry>,
    val factors: List<V2FactorImpact>,
    val factorsHome: Int,
    val factorsAway: Int,
    val factorsNeutral: Int,
    val biggestFactor: V2FactorImpact?,
)
