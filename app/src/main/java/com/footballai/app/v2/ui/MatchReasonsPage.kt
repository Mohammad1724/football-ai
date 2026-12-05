package com.footballai.app.v2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.v2.data.V2FactorSide
import com.footballai.app.v2.data.V2FormEntry
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.data.V2TeamForm
import com.footballai.app.v2.theme.LocalV2Palette

/**
 * Sub-page 2 (spec step 1): why the model predicts what it does.
 *
 * Every reason comes from a real model input — the factor bars are measured
 * by re-running the engine with that one input neutralised (see
 * V2Prediction). Nothing is narrated. When a factor is missing for a league
 * (Iran: xG, injuries) the page says so instead of omitting it silently.
 */
@Composable
fun MatchReasonsPage(analysis: V2MatchAnalysis) {
    val palette = LocalV2Palette.current
    val fixture = analysis.fixture
    val factors = analysis.factors

    // One-line summary of the biggest reason.
    val biggest = analysis.biggestFactor
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.accent.copy(alpha = 0.14f))
            .border(1.dp, palette.accent, RoundedCornerShape(14.dp))
            .padding(12.dp, 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "مهم‌ترین دلیل: ",
                color = palette.ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            if (biggest != null) {
                Text(
                    text = biggest.labelFa,
                    color = palette.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = " به نفع ",
                    color = palette.ink,
                    fontSize = 13.sp,
                )
                TeamNameText(
                    name = if (biggest.side == V2FactorSide.HOME) fixture.home.displayName else fixture.away.displayName,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Text(
                    text = "دو تیم خیلی به هم نزدیک‌اند؛ هیچ عاملی برتری محسوسی ندارد.",
                    color = palette.ink,
                    fontSize = 13.sp,
                )
            }
        }
    }

    // Mini league table for the two teams (same columns as the full table).
    MatchCard(title = "جایگاه در جدول", modifier = Modifier.padding(top = 12.dp)) {
        MiniTableHeader()
        analysisTableRows(analysis).forEach { row ->
            MiniTableRow(
                position = row.position,
                teamName = row.name,
                played = row.played,
                won = row.won,
                drawn = row.drawn,
                lost = row.lost,
                goalsFor = row.goalsFor,
                goalsAgainst = row.goalsAgainst,
                points = row.points,
                highlighted = row.teamId == fixture.home.teamId || row.teamId == fixture.away.teamId,
            )
        }
        if (analysisTableRows(analysis).isEmpty()) {
            Text(
                text = "جدول این رقابت در دسترس نیست.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
    }

    // Last-5 form, full match lists with opponent names and scores.
    FormCard(
        title = "۵ بازی اخیر — ${fixture.home.displayName}",
        form = analysis.homeForm5,
        modifier = Modifier.padding(top = 12.dp),
    )
    FormCard(
        title = "۵ بازی اخیر — ${fixture.away.displayName}",
        form = analysis.awayForm5,
        modifier = Modifier.padding(top = 12.dp),
    )

    // Goals averages.
    MatchCard(title = "میانگین گل (۵ بازی اخیر)", modifier = Modifier.padding(top = 12.dp)) {
        AveragesRow(
            label = "گل زده",
            home = analysis.homeForm5.avgGoalsFor,
            away = analysis.awayForm5.avgGoalsFor,
        )
        AveragesRow(
            label = "گل خورده",
            home = analysis.homeForm5.avgGoalsAgainst,
            away = analysis.awayForm5.avgGoalsAgainst,
        )
        AveragesRow(
            label = "کلین‌شیت",
            home = analysis.homeForm5.cleanSheets * 100.0 / analysis.homeForm5.matches.size.coerceAtLeast(1),
            away = analysis.awayForm5.cleanSheets * 100.0 / analysis.awayForm5.matches.size.coerceAtLeast(1),
            suffix = "٪",
        )
    }

    // Per-factor impact bars.
    MatchCard(title = "اثر هر عامل روی پیش‌بینی", modifier = Modifier.padding(top = 12.dp)) {
        if (factors.isEmpty()) {
            Text(
                text = "عاملی برای نمایش نیست.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
            )
        }
        factors.forEach { factor ->
            FactorBarRow(
                labelFa = factor.labelFa,
                deltaHomeWinPct = factor.deltaHomeWinPct,
                side = factor.side,
            )
        }
        HorizontalDivider(color = palette.rowDivider, thickness = 1.dp, modifier = Modifier.padding(vertical = 8.dp))
        Text(
            text = "در مجموع: ${intFa(analysis.factorsHome)} عامل به نفع ${fixture.home.displayName}، " +
                "${intFa(analysis.factorsAway)} عامل به نفع ${fixture.away.displayName}، " +
                "${intFa(analysis.factorsNeutral)} عامل خنثی",
            color = palette.ink,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }

    // Home / away record splits.
    MatchCard(title = "رکورد خانگی و خارج از خانه (۵ بازی اخیر)", modifier = Modifier.padding(top = 12.dp)) {
        SplitRow(
            label = "در خانه",
            home = "${intFa(analysis.homeForm5.homeWins)} برد، ${intFa(analysis.homeForm5.homeDraws)} مساوی، ${intFa(analysis.homeForm5.homeLosses)} باخت",
            away = "${intFa(analysis.awayForm5.awayWins)} برد، ${intFa(analysis.awayForm5.awayDraws)} مساوی، ${intFa(analysis.awayForm5.awayLosses)} باخت",
        )
        SplitRow(
            label = "خارج از خانه",
            home = "${intFa(analysis.homeForm5.awayWins)} برد، ${intFa(analysis.homeForm5.awayDraws)} مساوی، ${intFa(analysis.homeForm5.awayLosses)} باخت",
            away = "${intFa(analysis.awayForm5.homeWins)} برد، ${intFa(analysis.awayForm5.homeDraws)} مساوی، ${intFa(analysis.awayForm5.homeLosses)} باخت",
        )
    }

    // xG trend, where available.
    val xgAvailable = analysis.homeForm5.avgXgFor != null || analysis.awayForm5.avgXgFor != null
    MatchCard(title = "روند xG (۵ بازی اخیر)", modifier = Modifier.padding(top = 12.dp)) {
        if (!xgAvailable) {
            Text(
                text = "داده‌ی xG برای این لیگ در دسترس نیست — پیش‌بینی بدون ترکیب xG ساخته شده است.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
            )
        } else {
            AveragesRow(
                label = "xG ساخته‌شده",
                home = analysis.homeForm5.avgXgFor,
                away = analysis.awayForm5.avgXgFor,
            )
            AveragesRow(
                label = "xG خورده‌شده",
                home = analysis.homeForm5.avgXgAgainst,
                away = analysis.awayForm5.avgXgAgainst,
            )
        }
    }

    // Injured / suspended player names.
    MatchCard(title = "مصدومان و محرومان", modifier = Modifier.padding(top = 12.dp)) {
        val detail = analysis.detail
        val unavailable = detail?.unavailable
        if (unavailable == null) {
            Text(
                text = "اطلاعات مصدومان و محرومان این لیگ در دسترس نیست.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
            )
        } else {
            UnavailableRow(teamName = fixture.home.displayName, names = unavailable.home.map { it.name to it.reason })
            UnavailableRow(teamName = fixture.away.displayName, names = unavailable.away.map { it.name to it.reason })
            Text(
                text = "نام‌ها از منبع داده نمایش داده می‌شوند؛ اثر غیبت‌ها در این نسخه هنوز در محاسبه‌ی پیش‌بینی اعمال نشده است.",
                color = palette.inkFaint,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun MatchCard(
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
            modifier = Modifier.padding(bottom = 8.dp),
        )
        content()
    }
}

@Composable
private fun MiniTableHeader() {
    val palette = LocalV2Palette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "رتبه", color = palette.inkMuted, fontSize = 10.5.sp, modifier = Modifier.weight(0.7f), textAlign = TextAlign.Center)
        Text(text = "تیم", color = palette.inkMuted, fontSize = 10.5.sp, modifier = Modifier.weight(2.2f))
        listOf("بازی", "برد", "مساوی", "باخت", "زده", "خورده", "امتیاز").forEach {
            Text(text = it, color = palette.inkMuted, fontSize = 10.5.sp, modifier = Modifier.weight(0.75f), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun MiniTableRow(
    position: Int,
    teamName: String,
    played: Int,
    won: Int,
    drawn: Int,
    lost: Int,
    goalsFor: Int,
    goalsAgainst: Int,
    points: Int,
    highlighted: Boolean,
) {
    val palette = LocalV2Palette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(if (highlighted) Modifier.background(palette.accent.copy(alpha = 0.12f)) else Modifier)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = intFa(position), color = palette.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.7f), textAlign = TextAlign.Center)
        TeamNameText(name = teamName, modifier = Modifier.weight(2.2f), fontWeight = FontWeight.SemiBold)
        listOf(played, won, drawn, lost, goalsFor, goalsAgainst).forEach {
            Text(text = intFa(it), color = palette.ink, fontSize = 12.sp, modifier = Modifier.weight(0.75f), textAlign = TextAlign.Center)
        }
        Text(text = intFa(points), color = palette.ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(0.75f), textAlign = TextAlign.Center)
    }
}

private data class MiniRowData(
    val position: Int,
    val teamId: String,
    val name: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
)

/**
 * The two teams' rows of the league table. The table itself is carried in
 * the bundle the analysis was built from; it is attached to the analysis
 * through [V2MatchAnalysis.tableRows] by the view model (see V2Prediction).
 */
private fun analysisTableRows(analysis: V2MatchAnalysis): List<MiniRowData> =
    analysis.tableRows
        .filter { it.teamId == analysis.fixture.home.teamId || it.teamId == analysis.fixture.away.teamId }
        .map {
            MiniRowData(
                position = it.position,
                teamId = it.teamId,
                name = it.nameFa ?: it.name,
                played = it.played,
                won = it.won,
                drawn = it.drawn,
                lost = it.lost,
                goalsFor = it.goalsFor,
                goalsAgainst = it.goalsAgainst,
                points = it.points,
            )
        }

@Composable
private fun FormCard(title: String, form: V2TeamForm, modifier: Modifier = Modifier) {
    MatchCard(title = title, modifier = modifier) {
        if (form.matches.isEmpty()) {
            val palette = LocalV2Palette.current
            Text(text = "بازی‌ای برای نمایش نیست.", color = palette.inkMuted, fontSize = 12.5.sp)
            return@MatchCard
        }
        form.matches.forEachIndexed { index, entry ->
            if (index > 0) {
                HorizontalDivider(color = LocalV2Palette.current.rowDivider, thickness = 1.dp)
            }
            FormRow(entry)
        }
    }
}

@Composable
private fun FormRow(entry: V2FormEntry) {
    val palette = LocalV2Palette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamNameText(name = entry.opponentName, modifier = Modifier.weight(1f))
        Text(
            text = "${intFa(entry.goalsFor)}–${intFa(entry.goalsAgainst)}",
            color = palette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(
                    when (entry.result) {
                        'W' -> CorrectChipBackground
                        'L' -> palette.liveContainer
                        else -> palette.background
                    },
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = entry.result.toString(),
                color = when (entry.result) {
                    'W' -> CorrectChipText
                    'L' -> palette.live
                    else -> palette.inkMuted
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun AveragesRow(label: String, home: Double?, away: Double?, suffix: String = "") {
    val palette = LocalV2Palette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = palette.inkMuted, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Text(
            text = if (home == null) "—" else numFa(home) + suffix,
            color = palette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (away == null) "—" else numFa(away) + suffix,
            color = palette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SplitRow(label: String, home: String, away: String) {
    val palette = LocalV2Palette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = palette.inkMuted, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Text(text = home, color = palette.ink, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1.4f))
        Text(text = away, color = palette.ink, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1.4f))
    }
}

@Composable
private fun FactorBarRow(labelFa: String, deltaHomeWinPct: Double, side: V2FactorSide) {
    val palette = LocalV2Palette.current
    // Centre-zero bar: the fill runs from the centre toward the favoured
    // side; full half-width is 10 percentage points.
    val maxPp = 10.0
    val fraction = (kotlin.math.abs(deltaHomeWinPct) / maxPp).coerceIn(0.0, 1.0)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = labelFa, color = palette.ink, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            Text(
                text = when (side) {
                    V2FactorSide.HOME -> "به نفع میزبان ${numFa(kotlin.math.abs(deltaHomeWinPct))}٪"
                    V2FactorSide.AWAY -> "به نفع مهمان ${numFa(kotlin.math.abs(deltaHomeWinPct))}٪"
                    V2FactorSide.NEUTRAL -> "خنثی"
                },
                color = palette.inkMuted,
                fontSize = 11.5.sp,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.background),
        ) {
            if (side != V2FactorSide.NEUTRAL && fraction > 0.0) {
                val isHome = side == V2FactorSide.HOME
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f * fraction.toFloat())
                        .height(8.dp)
                        .align(if (isHome) Alignment.CenterEnd else Alignment.CenterStart)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isHome) palette.accent else palette.live),
                )
            }
        }
    }
}

@Composable
private fun UnavailableRow(teamName: String, names: List<Pair<String, String?>>) {
    val palette = LocalV2Palette.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(text = teamName, color = palette.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        if (names.isEmpty()) {
            Text(text = "بدون غایب مهم", color = palette.inkMuted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        } else {
            names.forEach { (name, reason) ->
                Text(
                    text = "• $name" + (reason?.let { " (${it})" } ?: ""),
                    color = palette.ink,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
