package com.footballai.app.v2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.theme.LocalV2Palette
import com.footballai.engine.confidence.ConfidenceLevel
import com.footballai.engine.model.MatchOutcome

val CorrectChipBackground = Color(0xFF14301F)
val CorrectChipText = Color(0xFF3FB96B)

/**
 * Sub-page 1 (spec step 1): the forecast LOCKED before kickoff.
 *
 * The numbers come from [V2MatchAnalysis.prediction], computed once from
 * history at data load — this page never recomputes and never shows a live
 * forecast. For a finished match the stored pre-kickoff forecast is shown
 * next to the actual result, with a correct/wrong verdict chip and the
 * match events (scorers, red cards).
 */
@Composable
fun MatchPredictionPage(analysis: V2MatchAnalysis) {
    val palette = LocalV2Palette.current
    val fixture = analysis.fixture
    val prediction = analysis.prediction
    val result = prediction.result
    val markets = result.markets
    val finished = fixture.status == "finished"
    val live = fixture.status == "live"

    val heroLabel: String
    val heroProb: Double
    when (prediction.predictedOutcome) {
        MatchOutcome.HOME_WIN -> {
            heroLabel = "برد ${fixture.home.displayName}"
            heroProb = markets.homeWin
        }
        MatchOutcome.DRAW -> {
            heroLabel = "مساوی"
            heroProb = markets.draw
        }
        MatchOutcome.AWAY_WIN -> {
            heroLabel = "برد ${fixture.away.displayName}"
            heroProb = markets.awayWin
        }
    }
    val confidenceFa = when (result.confidence.level) {
        ConfidenceLevel.HIGH -> "اطمینان بالا"
        ConfidenceLevel.MEDIUM -> "اطمینان متوسط"
        ConfidenceLevel.LOW, ConfidenceLevel.INSUFFICIENT -> "اطمینان کم"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "پیش‌بینی — قفل‌شده قبل از شروع بازی",
                color = palette.inkMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (finished && prediction.verdictCorrect != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (prediction.verdictCorrect) CorrectChipBackground else palette.liveContainer,
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (prediction.verdictCorrect) "پیش‌بینی درست ✓" else "پیش‌بینی غلط ✗",
                        color = if (prediction.verdictCorrect) CorrectChipText else palette.live,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (finished && fixture.homeScore != null && fixture.awayScore != null) {
            Text(
                text = "نتیجه‌ی نهایی: " +
                    "${intFa(fixture.homeScore)} – ${intFa(fixture.awayScore)}",
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 10.dp),
            )
        } else if (live && fixture.homeScore != null && fixture.awayScore != null) {
            Text(
                text = "در جریان بازی: " +
                    "${intFa(fixture.homeScore)} – ${intFa(fixture.awayScore)}" +
                    (fixture.minute?.let { " — دقیقه‌ی $it" } ?: ""),
                color = palette.live,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                text = "نتیجه‌ی زنده فقط نمایش داده می‌شود؛ پیش‌بینی همان قفل‌شده‌ی قبل از بازی است.",
                color = palette.inkMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        Text(
            text = heroLabel,
            color = palette.ink,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(top = 12.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pctFa(heroProb),
                color = palette.accentText,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = confidenceFa,
                    color = palette.accentText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (prediction.lowConfidence && prediction.lowConfidenceReason != null) {
            Text(
                text = "اطمینان کم: ${prediction.lowConfidenceReason}",
                color = palette.inkMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        // 3-segment probability bar, labels under their own segments.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
        ) {
            Box(
                modifier = Modifier
                    .weight(markets.homeWin.toFloat().coerceAtLeast(0.01f))
                    .height(8.dp)
                    .background(palette.accent),
            )
            Box(
                modifier = Modifier
                    .weight(markets.draw.toFloat().coerceAtLeast(0.01f))
                    .height(8.dp)
                    .background(palette.inkMuted),
            )
            Box(
                modifier = Modifier
                    .weight(markets.awayWin.toFloat().coerceAtLeast(0.01f))
                    .height(8.dp)
                    .background(palette.inkFaint),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = 5.dp)) {
            Text(
                text = "برد میزبان ${pctFa(markets.homeWin)}",
                color = palette.inkMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(markets.homeWin.toFloat().coerceAtLeast(0.01f)),
            )
            Text(
                text = "مساوی ${pctFa(markets.draw)}",
                color = palette.inkMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(markets.draw.toFloat().coerceAtLeast(0.01f)),
            )
            Text(
                text = "برد مهمان ${pctFa(markets.awayWin)}",
                color = palette.inkMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(markets.awayWin.toFloat().coerceAtLeast(0.01f)),
            )
        }

        Text(
            text = "محتمل‌ترین نتایج دقیق",
            color = palette.inkMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            result.mostLikelyScores.take(3).forEach { score ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .border(1.dp, palette.hairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "${intFa(score.homeGoals)}–${intFa(score.awayGoals)}  ${pctFa(score.probability)}",
                        color = palette.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.background)
                    .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Column {
                    Text(text = "هر دو تیم گل می‌زنند", color = palette.inkMuted, fontSize = 11.5.sp)
                    Text(
                        text = pctFa(markets.bttsYes),
                        color = palette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.background)
                    .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Column {
                    Text(text = "بالای ۲٫۵ گل", color = palette.inkMuted, fontSize = 11.5.sp)
                    Text(
                        text = pctFa(markets.over[2.5] ?: 0.0),
                        color = palette.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        Text(
            text = "گل‌های مورد انتظار: ${numFa(result.expectedHomeGoals)} – ${numFa(result.expectedAwayGoals)}",
            color = palette.inkMuted,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(top = 12.dp),
        )
    }

    // Match events for finished matches: scorers and red cards.
    val events = analysis.detail?.events.orEmpty()
        .filter { it.type == "goal" || it.type == "penalty_goal" || it.type == "red_card" }
    if (finished && events.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
                .padding(14.dp),
        ) {
            Text(
                text = "اتفاقات بازی",
                color = palette.ink,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            events.forEachIndexed { index, event ->
                if (index > 0) {
                    HorizontalDivider(color = palette.rowDivider, thickness = 1.dp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = intFa(event.minute) + "′",
                        color = palette.inkMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        // Fixed column: stoppage-time minutes ("45+3") are
                        // wider than plain ones and must not push the scorer
                        // column ragged or clip against it.
                        modifier = Modifier.width(40.dp).padding(end = 10.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (event.type) {
                                "red_card" -> "کارت قرمز — ${event.player ?: "بازیکن"}"
                                "penalty_goal" -> "گل (پنالتی) — ${event.player ?: ""}"
                                else -> "گل — ${event.player ?: ""}"
                            },
                            color = if (event.type == "red_card") palette.live else palette.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        event.assist?.removePrefix("assist by ")?.takeIf { it.isNotBlank() }?.let {
                            Text(text = "پاس گل: $it", color = palette.inkMuted, fontSize = 11.5.sp)
                        }
                    }
                    Text(
                        text = if (event.team == "home") fixture.home.displayName else fixture.away.displayName,
                        color = palette.inkMuted,
                        fontSize = 11.5.sp,
                    )
                }
            }
        }
    }

    Text(
        text = "پیش‌بینی با سابقه‌ی بازی‌های انجام‌شده تا قبل از شروع این بازی ساخته شده است.",
        color = palette.inkFaint,
        fontSize = 11.sp,
        modifier = Modifier.padding(top = 10.dp),
    )
}
