package com.footballai.app.v2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.v2.data.V2H2hEntry
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.data.V2TeamForm
import com.footballai.app.v2.theme.LocalV2Palette

/**
 * Sub-page 5 (spec step 1): last-5 / last-10 match stats for both teams
 * (toggleable), plus head-to-head. Head-to-head is DISPLAY ONLY — it was
 * backtested and rejected as a model input, so the page says so.
 */
@Composable
fun MatchStatsPage(analysis: V2MatchAnalysis) {
    val palette = LocalV2Palette.current
    var window by remember { mutableStateOf(5) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(palette.card)
            .border(1.dp, palette.hairline, RoundedCornerShape(999.dp))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(5, 10).forEach { option ->
            val selected = window == option
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) palette.accent else palette.card)
                    .clickable { window = option },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (option == 5) "۵ بازی اخیر" else "۱۰ بازی اخیر",
                    color = if (selected) palette.onAccent else palette.ink,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }

    val homeForm = if (window == 5) analysis.homeForm5 else analysis.homeForm10
    val awayForm = if (window == 5) analysis.awayForm5 else analysis.awayForm10

    StatsCard(
        title = "آمار ${if (window == 5) "۵" else "۱۰"} بازی اخیر",
        homeName = analysis.fixture.home.displayName,
        awayName = analysis.fixture.away.displayName,
        homeForm = homeForm,
        awayForm = awayForm,
        modifier = Modifier.padding(top = 12.dp),
    )

    Column(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Text(
            text = "رویارویی‌های مستقیم",
            color = palette.ink,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "فقط برای نمایش است و در پیش‌بینی اثری ندارد.",
            color = palette.inkFaint,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )
        if (analysis.h2h.isEmpty()) {
            Text(
                text = "رویارویی‌ای در داده‌ها ثبت نشده است.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
            )
        }
        analysis.h2h.forEachIndexed { index, entry ->
            if (index > 0) {
                HorizontalDivider(color = palette.rowDivider, thickness = 1.dp)
            }
            H2hRow(entry)
        }
    }
}

@Composable
private fun StatsCard(
    title: String,
    homeName: String,
    awayName: String,
    homeForm: V2TeamForm,
    awayForm: V2TeamForm,
    modifier: Modifier = Modifier,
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
        StatRow(label = "تیم", home = homeName, away = awayName, bold = true)
        StatRow(
            label = "برد / مساوی / باخت",
            home = "${intFa(homeForm.wins)} / ${intFa(homeForm.draws)} / ${intFa(homeForm.losses)}",
            away = "${intFa(awayForm.wins)} / ${intFa(awayForm.draws)} / ${intFa(awayForm.losses)}",
        )
        StatRow(label = "میانگین گل زده", home = numFa(homeForm.avgGoalsFor), away = numFa(awayForm.avgGoalsFor))
        StatRow(label = "میانگین گل خورده", home = numFa(homeForm.avgGoalsAgainst), away = numFa(awayForm.avgGoalsAgainst))
        StatRow(label = "کلین‌شیت", home = intFa(homeForm.cleanSheets), away = intFa(awayForm.cleanSheets))
        val homeBtts = homeForm.matches.count { it.goalsFor > 0 && it.goalsAgainst > 0 }
        val awayBtts = awayForm.matches.count { it.goalsFor > 0 && it.goalsAgainst > 0 }
        StatRow(
            label = "هر دو تیم گل زدند",
            home = "${intFa(homeBtts)} از ${intFa(homeForm.matches.size)} بازی",
            away = "${intFa(awayBtts)} از ${intFa(awayForm.matches.size)} بازی",
        )
        if (homeForm.avgXgFor != null || awayForm.avgXgFor != null) {
            StatRow(
                label = "میانگین xG زده",
                home = homeForm.avgXgFor?.let { numFa(it) } ?: "—",
                away = awayForm.avgXgFor?.let { numFa(it) } ?: "—",
            )
        } else {
            Text(
                text = "داده‌ی xG برای این لیگ در دسترس نیست.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun StatRow(label: String, home: String, away: String, bold: Boolean = false) {
    val palette = LocalV2Palette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = palette.inkMuted, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Text(
            text = home,
            color = palette.ink,
            fontSize = 12.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = away,
            color = palette.ink,
            fontSize = 12.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun H2hRow(entry: V2H2hEntry) {
    val palette = LocalV2Palette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamNameText(name = entry.homeName, modifier = Modifier.weight(1f))
        Text(
            text = "${intFa(entry.homeGoals)}–${intFa(entry.awayGoals)}",
            color = palette.ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        TeamNameText(name = entry.awayName, modifier = Modifier.weight(1f))
    }
}
