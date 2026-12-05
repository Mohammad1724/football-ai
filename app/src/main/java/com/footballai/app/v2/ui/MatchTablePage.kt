package com.footballai.app.v2.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.theme.LocalV2Palette

/**
 * Sub-page 4 (spec step 1): the competition's full league table, with the
 * two teams of this match highlighted.
 */
@Composable
fun MatchTablePage(analysis: V2MatchAnalysis) {
    val palette = LocalV2Palette.current
    val fixture = analysis.fixture
    val rows = analysis.tableRows

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.card)
            .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
            .padding(12.dp, 10.dp),
    ) {
        Text(
            text = analysis.league.nameFa,
            color = palette.ink,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        if (rows.isEmpty()) {
            Text(
                text = "جدول این رقابت در دسترس نیست.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(4.dp),
            )
            return@Column
        }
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
        rows.forEach { row ->
            val highlighted = row.teamId == fixture.home.teamId || row.teamId == fixture.away.teamId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (highlighted) Modifier.background(palette.accent.copy(alpha = 0.12f)) else Modifier)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = intFa(row.position), color = palette.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.7f), textAlign = TextAlign.Center)
                TeamNameText(name = row.nameFa ?: row.name, modifier = Modifier.weight(2.2f), fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal)
                listOf(row.played, row.won, row.drawn, row.lost, row.goalsFor, row.goalsAgainst).forEach {
                    Text(text = intFa(it), color = palette.ink, fontSize = 12.sp, modifier = Modifier.weight(0.75f), textAlign = TextAlign.Center)
                }
                Text(text = intFa(row.points), color = palette.ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(0.75f), textAlign = TextAlign.Center)
            }
        }
    }
}
