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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.v2.V2Dates
import com.footballai.app.v2.V2League
import com.footballai.app.v2.data.V2DataState
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.data.V2SettledPrediction
import com.footballai.app.v2.data.accuracyOf
import com.footballai.app.v2.data.alwaysHomeAccuracy
import com.footballai.app.v2.data.deriveSettled
import com.footballai.app.v2.data.honestyCheck
import com.footballai.app.v2.data.insightLine
import com.footballai.app.v2.data.predictedProbability
import com.footballai.app.v2.data.weeklyTrend
import com.footballai.app.v2.theme.LocalV2Palette
import java.time.Instant
import java.time.LocalDate

private enum class HistoryRange(val labelFa: String, val days: Int?) {
    SEVEN("۷ روز", 7),
    THIRTY("۳۰ روز", 30),
    ALL("همه", null),
}

/**
 * History tab (spec step 3): the track record of the locked forecasts.
 *
 * Everything is computed from the stored forecasts ([deriveSettled]) — the
 * engine is never re-run here. Low-confidence forecasts are counted
 * separately so they cannot flatter or pollute the headline number. When
 * nothing is settled yet the structure stays visible with «—» and honest
 * empty notes instead of invented sample numbers.
 */
@Composable
fun HistoryScreen(
    data: V2DataState,
    analyses: Map<Long, V2MatchAnalysis>,
    onMatchClick: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalV2Palette.current
    val today = remember { LocalDate.now() }
    var rangeIndex by rememberSaveable { mutableIntStateOf(0) }
    val range = HistoryRange.entries[rangeIndex]
    val liveById = remember(data.live) {
        data.live?.matches?.associateBy { it.id } ?: emptyMap()
    }
    val settledAll = remember(analyses, liveById) { deriveSettled(analyses, liveById) }
    val settled = remember(settledAll, range, today) {
        val days = range.days ?: return@remember settledAll
        val from = today.minusDays((days - 1).toLong())
        settledAll.filter { prediction ->
            V2Dates.localDate(Instant.ofEpochMilli(prediction.kickoffMs)) >= from
        }
    }
    val overall = accuracyOf(settled)
    val insight = remember(settled) { insightLine(settled) }
    val highBand = remember(settled) { settled.filter { !it.analysis.prediction.lowConfidence } }
    val lowBand = remember(settled) { settled.filter { it.analysis.prediction.lowConfidence } }
    val baseline = remember(settled) { alwaysHomeAccuracy(settled) }
    val honesty = remember(settled) { honestyCheck(settled) }
    val trend = remember(settled) { weeklyTrend(settled) }
    val byLeague: List<Pair<V2League, List<V2SettledPrediction>>> = remember(settled) {
        settled.groupBy { it.analysis.league }
            .entries.sortedByDescending { it.value.size }
            .map { it.key to it.value }
    }
    val formStrip = remember(settled) { settled.take(10) }

    Column(modifier = modifier.fillMaxSize()) {
        V2TopBar(title = "سابقه", onSettingsClick = onSettingsClick)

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

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 14.dp, end = 14.dp, top = 4.dp, bottom = V2FloatingBarInset,
                ),
                verticalArrangement = Arrangement.spacedBy(V2CardGap),
            ) {
                // Range toggle — filters every section below it.
                item(key = "range-toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.card)
                            .border(1.dp, palette.hairline, RoundedCornerShape(999.dp))
                            .padding(4.dp),
                    ) {
                        HistoryRange.entries.forEachIndexed { index, option ->
                            val selected = index == rangeIndex
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .then(
                                        if (selected) Modifier.background(palette.accent)
                                        else Modifier,
                                    )
                                    .clickable { rangeIndex = index },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = option.labelFa,
                                    color = if (selected) palette.onAccent else palette.inkMuted,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                // Honest empty state: the structure stays visible (hero «—»,
                // sections with their empty notes) instead of invented numbers.
                if (settled.isEmpty()) {
                    item(key = "range-empty") {
                        V2EmptyState(
                            title = "هنوز پیش‌بینی تسویه‌شده‌ای نیست",
                            subtitle = if (settledAll.isEmpty()) {
                                "به‌محض تمام شدن بازی‌های پیش‌بینی‌شده، سابقه‌ی دقت پیش‌بینی‌ها این‌جا ساخته می‌شود."
                            } else {
                                "در این بازه پیش‌بینی تسویه‌شده‌ای نیست — بازه‌ی بزرگ‌تری را انتخاب کن."
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (insight != null) {
                        item(key = "insight") {
                            SectionCard(title = "جمع‌بندی") {
                                Text(
                                    text = insight,
                                    color = palette.ink,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    // Hero: overall accuracy as the big number.
                    item(key = "hero") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.card)
                                .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "دقت کلی",
                                color = palette.inkMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = overall?.let { pctFa(it) } ?: "—",
                                color = palette.accentText,
                                fontSize = 48.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                            Text(
                                text = "از ${intFa(settled.size)} پیش‌بینی تسویه‌شده" +
                                    (if (range.days != null) " در ${range.labelFa} اخیر" else ""),
                                color = palette.inkMuted,
                                fontSize = 12.5.sp,
                            )
                        }
                    }

                    // Accuracy by confidence — low-confidence counted separately.
                    item(key = "by-confidence") {
                        SectionCard(title = "دقت بر اساس اطمینان") {
                            AccuracyBarRow(
                                label = "اطمینان متوسط و بالا",
                                predictions = highBand,
                            )
                            AccuracyBarRow(
                                label = "اطمینان کم — جدا شمرده می‌شود",
                                predictions = lowBand,
                                mutedBar = true,
                            )
                        }
                    }

                    // Accuracy by league.
                    item(key = "by-league") {
                        SectionCard(title = "دقت بر اساس لیگ") {
                            if (byLeague.isEmpty()) {
                                Text(
                                    text = "هنوز داده‌ای نیست.",
                                    color = palette.inkMuted,
                                    fontSize = 12.5.sp,
                                )
                            }
                            byLeague.forEachIndexed { index, (league, predictions) ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = palette.rowDivider,
                                        thickness = 1.dp,
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                                AccuracyBarRow(label = league.nameFa, predictions = predictions)
                            }
                        }
                    }

                    // Baseline comparison: model vs always picking the home team.
                    item(key = "baseline") {
                        SectionCard(title = "مقایسه با خط مبنا") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "مدل",
                                    color = palette.ink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = overall?.let { pctFa(it) } ?: "—",
                                    color = palette.accentText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Text(
                                    text = "همیشه میزبان",
                                    color = palette.ink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = baseline?.let { pctFa(it) } ?: "—",
                                    color = palette.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            if (overall != null && baseline != null) {
                                val diff = ((overall - baseline) * 100.0).toInt()
                                Text(
                                    text = when {
                                        diff > 0 -> "مدل ${intFa(diff)} واحد درصد بهتر از همیشه-میزبان است."
                                        diff < 0 -> "مدل ${intFa(-diff)} واحد درصد بدتر از همیشه-میزبان است."
                                        else -> "مدل دقیقاً برابر همیشه-میزبان است."
                                    },
                                    color = palette.inkMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            Text(
                                text = "خط مبنا یعنی در همه‌ی بازی‌ها برد میزبان را انتخاب کنیم.",
                                color = palette.inkFaint,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }

                    // Probability-honesty check.
                    item(key = "honesty") {
                        SectionCard(title = "صداقت احتمال") {
                            if (honesty == null) {
                                Text(
                                    text = "هنوز پیش‌بینی با احتمال بالای ۶۰٪ تسویه نشده است.",
                                    color = palette.inkMuted,
                                    fontSize = 12.5.sp,
                                )
                            } else {
                                val (total, correct) = honesty
                                Text(
                                    text = "وقتی گفتیم بالای ۶۰٪، در ${intFa(correct)} از ${intFa(total)}" +
                                        " بازی درست بودیم — ${pctFa(correct.toDouble() / total)}.",
                                    color = palette.ink,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    // Weekly accuracy trend — simple bars, no new library.
                    item(key = "trend") {
                        SectionCard(title = "روند دقت هفتگی") {
                            if (trend.isEmpty()) {
                                Text(
                                    text = "هنوز داده‌ی هفتگی نیست.",
                                    color = palette.inkMuted,
                                    fontSize = 12.5.sp,
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp),
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    trend.forEach { week ->
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Text(
                                                text = pctFa(week.accuracy),
                                                color = palette.ink,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(28.dp)
                                                    .height(
                                                        (week.accuracy * 110.0).dp
                                                            .coerceAtLeast(4.dp),
                                                    )
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(palette.accent),
                                            )
                                            Text(
                                                text = V2Dates.fullDayFa(week.weekStart)
                                                    .substringAfter(' '),
                                                color = palette.inkMuted,
                                                fontSize = 10.5.sp,
                                                modifier = Modifier.padding(top = 6.dp),
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "${intFa(week.total)} بازی",
                                                color = palette.inkFaint,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Last-10 form strip — newest first.
                    item(key = "form-strip") {
                        SectionCard(title = "۱۰ پیش‌بینی آخر — جدیدترین اول") {
                            if (formStrip.isEmpty()) {
                                Text(
                                    text = "هنوز پیش‌بینی تسویه‌شده‌ای نیست.",
                                    color = palette.inkMuted,
                                    fontSize = 12.5.sp,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                formStrip.forEach { prediction ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(palette.background)
                                            .border(1.dp, palette.hairline, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (prediction.correct) "✓" else "✗",
                                            color = if (prediction.correct) CorrectChipText else palette.live,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Recent settled predictions — tapping opens the match page.
                    if (settled.isEmpty()) {
                        item(key = "recent-empty") {
                            SectionCard(title = "پیش‌بینی‌های اخیر تسویه‌شده") {
                                Text(
                                    text = "هنوز پیش‌بینی تسویه‌شده‌ای نیست.",
                                    color = palette.inkMuted,
                                    fontSize = 12.5.sp,
                                )
                            }
                        }
                    } else {
                        item(key = "recent-heading") {
                            V2SectionLabel(text = "پیش‌بینی‌های اخیر تسویه‌شده")
                        }
                        items(settled, key = { it.analysis.fixture.id }) { prediction ->
                            SettledCard(prediction = prediction, onClick = {
                                onMatchClick(prediction.analysis.fixture.id)
                            })
                        }
                    }
            }
        }
    }
}

/** A titled card used by the history sections. */
@Composable
private fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = LocalV2Palette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(
            text = title,
            color = palette.ink,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        content()
    }
}

/** One accuracy row: label + count, value, and a thin bar (value is also text). */
@Composable
private fun AccuracyBarRow(
    label: String,
    predictions: List<V2SettledPrediction>,
    mutedBar: Boolean = false,
) {
    val palette = LocalV2Palette.current
    val accuracy = accuracyOf(predictions)
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = palette.ink,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${intFa(predictions.size)} بازی",
                color = palette.inkMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(end = 10.dp),
            )
            Text(
                text = accuracy?.let { pctFa(it) } ?: "—",
                color = if (mutedBar) palette.inkMuted else palette.accentText,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.background),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((accuracy ?: 0.0).toFloat().coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (mutedBar) palette.inkMuted else palette.accent),
            )
        }
    }
}

/** One settled forecast: teams + final score, locked pick, درست/غلط chip. */
@Composable
private fun SettledCard(
    prediction: V2SettledPrediction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalV2Palette.current
    val analysis = prediction.analysis
    val fixture = analysis.fixture
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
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
                Text(
                    text = "${intFa(prediction.homeScore)} - ${intFa(prediction.awayScore)}",
                    color = palette.ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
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
                color = palette.inkMuted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (prediction.correct) CorrectChipBackground else palette.liveContainer,
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (prediction.correct) "درست ✓" else "غلط ✗",
                    color = if (prediction.correct) CorrectChipText else palette.live,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
