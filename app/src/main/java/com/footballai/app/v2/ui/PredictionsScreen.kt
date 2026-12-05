package com.footballai.app.v2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.v2.V2Dates
import com.footballai.app.v2.V2League
import com.footballai.app.v2.V2Leagues
import com.footballai.app.v2.data.V2DataState
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.data.deriveUpcoming
import com.footballai.app.v2.data.predictedProbability
import com.footballai.app.v2.theme.LocalV2Palette
import com.footballai.engine.confidence.ConfidenceLevel
import com.footballai.engine.model.MatchOutcome
import java.time.LocalDate

/**
 * Predictions tab (spec steps 1+3): the most confident upcoming forecasts
 * first, then ALL upcoming predictions grouped by league (user's settings
 * order) and day. Every row shows the teams, kickoff time, the predicted
 * outcome with its probability, and the confidence chip; tapping a row opens
 * the slice-3 match page for that match.
 *
 * The rows read the forecasts slice 3 already stored — nothing is recomputed
 * here. Low-confidence forecasts are shown but marked «اطمینان کم» with the
 * reason, and never appear in the top-picks section.
 *
 * NOTE on «اطمینان بالا»: the engine only awards HIGH to a calibrated model,
 * and the v2 pipeline runs uncalibrated (CalibrationModel.NONE), so no stored
 * forecast is HIGH today. The top-picks section therefore shows the
 * highest-confidence forecasts actually available — non-low-confidence,
 * highest predicted probability first — and the chips always show the real
 * level (never a claimed HIGH). When calibration lands in a later slice,
 * HIGH forecasts will surface here first automatically.
 */
@Composable
fun PredictionsScreen(
    data: V2DataState,
    analyses: Map<Long, V2MatchAnalysis>,
    leagueOrderSlugs: List<String>,
    hiddenLeagues: Set<String>,
    onMatchClick: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalV2Palette.current
    val today = remember { LocalDate.now() }
    val liveById = remember(data.live) {
        data.live?.matches?.associateBy { it.id } ?: emptyMap()
    }
    val visibleLeagues = remember(leagueOrderSlugs, hiddenLeagues) {
        V2Leagues.resolveOrder(leagueOrderSlugs).filter { it.slug !in hiddenLeagues }
    }
    val upcoming = remember(analyses, liveById) { deriveUpcoming(analyses, liveById) }
    val topPicks = remember(upcoming, today) {
        upcoming
            .filter { analysis ->
                !analysis.prediction.lowConfidence &&
                    V2Dates.parseInstant(analysis.fixture.kickoffUtc)
                        ?.let { V2Dates.localDate(it) == today } == true
            }
            .sortedByDescending { it.predictedProbability() }
            .take(5)
    }
    // League (settings order) -> day -> forecasts, soonest day first.
    val groups: List<Triple<V2League, LocalDate, List<V2MatchAnalysis>>> =
        remember(upcoming, visibleLeagues) {
            visibleLeagues.flatMap { league ->
                upcoming
                    .filter { it.league.slug == league.slug }
                    .groupBy { analysis ->
                        V2Dates.parseInstant(analysis.fixture.kickoffUtc)
                            ?.let { V2Dates.localDate(it) } ?: LocalDate.MAX
                    }
                    .toSortedMap()
                    .map { (day, dayAnalyses) ->
                        Triple(league, day, dayAnalyses.sortedBy { it.fixture.kickoffUtc })
                    }
            }
        }

    Column(modifier = modifier.fillMaxSize()) {
        V2TopBar(title = "پیش‌بینی‌ها", onSettingsClick = onSettingsClick)

        when {
            !data.loaded -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(28.dp))
                    Text(
                        text = "در حال بارگذاری…",
                        color = palette.inkMuted,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }

            upcoming.isEmpty() -> V2EmptyState(
                title = "هنوز پیش‌بینی‌ای برای نمایش نیست",
                subtitle = "پیش‌بینی بازی‌های پیش رو به‌محض آماده شدن داده‌ها این‌جا می‌آید.",
                modifier = Modifier.fillMaxSize(),
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 14.dp, end = 14.dp, top = 4.dp, bottom = V2FloatingBarInset,
                ),
                verticalArrangement = Arrangement.spacedBy(V2CardGap),
            ) {
                item(key = "top-picks-heading") {
                    V2SectionLabel(text = "مطمئن‌ترین‌های امروز")
                }
                item(key = "top-picks") {
                    if (topPicks.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.card)
                                .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                        ) {
                            Text(
                                text = "امروز پیش‌بینی با اطمینان بالا ثبت نشده است.",
                                color = palette.inkMuted,
                                fontSize = 12.5.sp,
                            )
                        }
                    } else {
                        ForecastCard(
                            rows = topPicks,
                            onMatchClick = onMatchClick,
                        )
                    }
                }
                item(key = "all-heading") {
                    V2SectionLabel(text = "همه‌ی پیش‌بینی‌های آینده")
                }
                items(groups, key = { (league, day, _) -> "${league.slug}-${day.toEpochDay()}" }) {
                    (league, day, dayAnalyses) ->
                    ForecastCard(
                        title = league.nameFa,
                        subtitle = V2Dates.fullDayFa(day),
                        rows = dayAnalyses,
                        onMatchClick = onMatchClick,
                    )
                }
            }
        }
    }
}

/** Predicted outcome without embedding a Latin team name in the RTL line. */
fun predictedOutcomeLabel(analysis: V2MatchAnalysis): String = when (analysis.prediction.predictedOutcome) {
    MatchOutcome.HOME_WIN -> "برد میزبان"
    MatchOutcome.DRAW -> "مساوی"
    MatchOutcome.AWAY_WIN -> "برد مهمان"
}

fun confidenceLabelFa(level: ConfidenceLevel): String = when (level) {
    ConfidenceLevel.HIGH -> "اطمینان بالا"
    ConfidenceLevel.MEDIUM -> "اطمینان متوسط"
    ConfidenceLevel.LOW, ConfidenceLevel.INSUFFICIENT -> "اطمینان کم"
}

@Composable
fun ConfidenceChip(level: ConfidenceLevel, modifier: Modifier = Modifier) {
    val palette = LocalV2Palette.current
    val low = level == ConfidenceLevel.LOW || level == ConfidenceLevel.INSUFFICIENT
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .then(
                if (low) {
                    Modifier
                        .background(palette.background)
                        .border(1.dp, palette.hairline, RoundedCornerShape(999.dp))
                } else {
                    Modifier.background(palette.accent.copy(alpha = 0.14f))
                },
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = confidenceLabelFa(level),
            color = if (low) palette.inkMuted else palette.accentText,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** A card of forecast rows with hairline dividers between them. */
@Composable
private fun ForecastCard(
    rows: List<V2MatchAnalysis>,
    onMatchClick: (Long) -> Unit,
    title: String? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalV2Palette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp)),
    ) {
        if (title != null) {
            Text(
                text = title,
                color = palette.ink,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp),
            )
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = palette.inkMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(
                    start = 14.dp, end = 14.dp, top = 2.dp, bottom = 4.dp,
                ),
            )
        }
        rows.forEachIndexed { index, analysis ->
            if (index > 0 || title != null || subtitle != null) {
                HorizontalDivider(
                    color = palette.rowDivider,
                    thickness = 1.dp,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
            PredictionRow(
                analysis = analysis,
                onClick = { onMatchClick(analysis.fixture.id) },
            )
        }
        Box(modifier = Modifier.height(6.dp))
    }
}

/**
 * One upcoming forecast: teams + kickoff time on the first line, the locked
 * predicted outcome with its probability and the confidence chip on the
 * second. The whole row is one tap target (≥48dp tall) opening the match.
 */
@Composable
private fun PredictionRow(
    analysis: V2MatchAnalysis,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalV2Palette.current
    val fixture = analysis.fixture
    val prediction = analysis.prediction
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamNameText(
                name = fixture.home.displayName,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            Box(
                modifier = Modifier.width(72.dp),
                contentAlignment = Alignment.Center,
            ) {
                val kickoff = V2Dates.parseInstant(fixture.kickoffUtc)
                Text(
                    text = kickoff?.let { V2Dates.timeFa(it) } ?: "—",
                    color = palette.inkMuted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            TeamNameText(
                name = fixture.away.displayName,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${predictedOutcomeLabel(analysis)}  ${pctFa(analysis.predictedProbability())}",
                color = palette.accentText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.weight(1f))
            ConfidenceChip(level = prediction.result.confidence.level)
        }
        if (prediction.lowConfidence && prediction.lowConfidenceReason != null) {
            Text(
                text = "اطمینان کم: ${prediction.lowConfidenceReason}",
                color = palette.inkMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
