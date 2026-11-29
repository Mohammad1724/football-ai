package com.footballai.app.v2.data

import com.footballai.engine.model.MatchOutcome
import java.time.LocalDate
import java.time.temporal.WeekFields

/**
 * Slice 4: settled vs upcoming, derived ONLY from the forecasts slice 3
 * already stored ([V2MatchAnalysis]) plus the result that actually happened.
 *
 * A forecast is settled when its match is finished and a result exists. The
 * result comes from the bundle first, with the live file ([V2LiveDto]) winning
 * when it carries the same match — live.json is regenerated every few minutes
 * while the bundle is daily. Accuracy is computed from the stored locked
 * forecasts only; the engine is never re-run at view time.
 *
 * Nothing here fabricates data: an empty settled list means the history tab
 * shows its honest empty state, not sample numbers.
 */
data class V2SettledPrediction(
    val analysis: V2MatchAnalysis,
    val correct: Boolean,
    val homeScore: Int,
    val awayScore: Int,
    val kickoffMs: Long,
)

/** Probability of the outcome the locked forecast picked. */
fun V2MatchAnalysis.predictedProbability(): Double =
    prediction.result.outcomeProbability(prediction.predictedOutcome)

/** The live overlay wins over the bundle's own fields (same rule as V2MatchRow). */
private fun effectiveStatus(
    analysis: V2MatchAnalysis,
    liveById: Map<Long, V2LiveMatchDto>,
): String = liveById[analysis.fixture.id]?.status ?: analysis.fixture.status

private fun effectiveScores(
    analysis: V2MatchAnalysis,
    liveById: Map<Long, V2LiveMatchDto>,
): Pair<Int, Int>? {
    val live = liveById[analysis.fixture.id]
    val home = live?.homeScore ?: analysis.fixture.homeScore
    val away = live?.awayScore ?: analysis.fixture.awayScore
    return if (home != null && away != null) home to away else null
}

private fun kickoffMs(analysis: V2MatchAnalysis): Long =
    com.footballai.app.v2.V2Dates.parseInstant(analysis.fixture.kickoffUtc)?.toEpochMilli()
        ?: Long.MAX_VALUE

/** Finished matches with a result, newest kickoff first. */
fun deriveSettled(
    analyses: Map<Long, V2MatchAnalysis>,
    liveById: Map<Long, V2LiveMatchDto>,
): List<V2SettledPrediction> = analyses.values.mapNotNull { analysis ->
    if (effectiveStatus(analysis, liveById) != "finished") return@mapNotNull null
    val (homeScore, awayScore) = effectiveScores(analysis, liveById) ?: return@mapNotNull null
    val actual = when {
        homeScore > awayScore -> MatchOutcome.HOME_WIN
        homeScore < awayScore -> MatchOutcome.AWAY_WIN
        else -> MatchOutcome.DRAW
    }
    V2SettledPrediction(
        analysis = analysis,
        correct = actual == analysis.prediction.predictedOutcome,
        homeScore = homeScore,
        awayScore = awayScore,
        kickoffMs = kickoffMs(analysis),
    )
}.sortedByDescending { it.kickoffMs }

/** Not-yet-played matches with a stored forecast, soonest kickoff first. */
fun deriveUpcoming(
    analyses: Map<Long, V2MatchAnalysis>,
    liveById: Map<Long, V2LiveMatchDto>,
): List<V2MatchAnalysis> = analyses.values
    .filter { effectiveStatus(it, liveById) == "upcoming" }
    .sortedBy { kickoffMs(it) }

/** Share correct, or null when there is nothing to measure yet. */
fun accuracyOf(settled: List<V2SettledPrediction>): Double? =
    if (settled.isEmpty()) null else settled.count { it.correct }.toDouble() / settled.size

/**
 * The always-home baseline: the share of settled matches the home team won.
 * Beating it is the minimum bar for the model to be worth anything.
 */
fun alwaysHomeAccuracy(settled: List<V2SettledPrediction>): Double? {
    if (settled.isEmpty()) return null
    val homeWins = settled.count { it.homeScore > it.awayScore }
    return homeWins.toDouble() / settled.size
}

/**
 * Probability-honesty check: of the settled forecasts whose picked outcome
 * was given a probability above [threshold], how many were right?
 * Returns (total, correct), or null when no settled forecast clears the bar.
 */
fun honestyCheck(
    settled: List<V2SettledPrediction>,
    threshold: Double = 0.60,
): Pair<Int, Int>? {
    val above = settled.filter { it.analysis.predictedProbability() > threshold }
    return if (above.isEmpty()) null else above.size to above.count { it.correct }
}

/** One week of settled forecasts: the week's Monday plus its accuracy. */
data class V2WeekAccuracy(
    val weekStart: LocalDate,
    val total: Int,
    val correct: Int,
) {
    val accuracy: Double get() = if (total == 0) 0.0 else correct.toDouble() / total
}

/** Weekly accuracy trend, oldest week first, at most the last [maxWeeks]. */
fun weeklyTrend(settled: List<V2SettledPrediction>, maxWeeks: Int = 8): List<V2WeekAccuracy> {
    val weekFields = WeekFields.ISO
    return settled
        .groupBy { prediction ->
            com.footballai.app.v2.V2Dates.localDate(
                java.time.Instant.ofEpochMilli(prediction.kickoffMs),
            ).with(weekFields.dayOfWeek(), 1L)
        }
        .map { (weekStart, predictions) ->
            V2WeekAccuracy(
                weekStart = weekStart,
                total = predictions.size,
                correct = predictions.count { it.correct },
            )
        }
        .sortedBy { it.weekStart }
        .takeLast(maxWeeks)
}

private fun pctInt(accuracy: Double): String =
    com.footballai.app.core.Formatters.localizeDigits("%.0f".format(accuracy * 100.0), "fa") + "٪"

private fun countFa(n: Int): String =
    com.footballai.app.core.Formatters.localizeDigits(n.toString(), "fa")

/**
 * One-line insight computed from the real numbers, or null when there is
 * not enough settled data to say anything honest. Prefers the best league
 * with at least 3 settled forecasts, then the best confidence band.
 */
fun insightLine(settled: List<V2SettledPrediction>): String? {
    if (settled.size < 3) return null
    val overall = accuracyOf(settled) ?: return null
    val bestLeague = settled
        .groupBy { it.analysis.league }
        .mapValues { (_, predictions) -> predictions to accuracyOf(predictions) }
        .filter { (_, pair) -> pair.first.size >= 3 && pair.second != null }
        .maxByOrNull { (_, pair) -> pair.second ?: 0.0 }
    if (bestLeague != null) {
        val (league, pair) = bestLeague
        val (predictions, accuracy) = pair
        return "بهترین عملکرد در ${league.nameFa} با ${pctInt(accuracy ?: 0.0)}" +
            " دقت در ${countFa(predictions.size)} بازی — دقت کلی ${pctInt(overall)} است."
    }
    val highBand = settled.filter { !it.analysis.prediction.lowConfidence }
    val lowBand = settled.filter { it.analysis.prediction.lowConfidence }
    val highAcc = accuracyOf(highBand)
    val lowAcc = accuracyOf(lowBand)
    if (highBand.size >= 3 && highAcc != null && lowAcc != null && highAcc > lowAcc) {
        return "پیش‌بینی‌های با اطمینان بالاتر دقیق‌تر بوده‌اند" +
            " (${pctInt(highAcc)} در برابر ${pctInt(lowAcc)} برای اطمینان کم)."
    }
    return "تا اینجا ${countFa(settled.size)} پیش‌بینی تسویه شده با دقت کلی ${pctInt(overall)}."
}
