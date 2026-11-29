package com.footballai.app.v2.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.data.V2PlayerDto
import com.footballai.app.v2.data.V2TeamLineupDto
import com.footballai.app.v2.theme.LocalV2Palette

private val PitchGreenA = Color(0xFF17703A)
private val PitchGreenB = Color(0xFF125C2F)
private val PitchLine = Color.White.copy(alpha = 0.55f)
private val PitchLineGlow = Color.White.copy(alpha = 0.18f)
private val JerseyHomeTop = Color(0xFFF0564F)
private val JerseyHomeBottom = Color(0xFFB3261E)
private val JerseyAwayTop = Color(0xFFFFFFFF)
private val JerseyAwayBottom = Color(0xFFD8DEE4)
private val JerseyGkTop = Color(0xFFFFE97A)
private val JerseyGkBottom = Color(0xFFF5B800)
private val NameLabelBackground = Color.Black.copy(alpha = 0.55f)

/**
 * Sub-page 3 (spec step 1): BOTH teams on ONE vertical pitch, each in its
 * own half, players as gradient jersey markers with shirt numbers — the
 * locked design (text lists and plain number dots were rejected). The away
 * side wears its second kit (white) so the two red teams never blend.
 * Under the pitch, one card per team with the coach's name and substitutes.
 *
 * Before lineups publish (~1h before kickoff) the placeholder applies.
 */
@Composable
fun MatchLineupsPage(analysis: V2MatchAnalysis) {
    val palette = LocalV2Palette.current
    val fixture = analysis.fixture
    val lineups = analysis.detail?.lineups
    val home = lineups?.home
    val away = lineups?.away
    val hasHome = home?.starters?.isNotEmpty() == true
    val hasAway = away?.starters?.isNotEmpty() == true

    if (!hasHome || !hasAway) {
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
                text = if (fixture.status == "finished") {
                    "ترکیب رسمی این بازی منتشر نشده است."
                } else {
                    "ترکیب رسمی حدود یک ساعت قبل از شروع بازی منتشر می‌شود."
                },
                color = palette.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "به‌محض انتشار، این صفحه با ترکیب دو تیم به‌روز می‌شود.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, PitchLine, RoundedCornerShape(16.dp)),
    ) {
        val pitchWidth = maxWidth
        val pitchHeight = pitchWidth * 1.52f
        val textMeasurer = rememberTextMeasurer()
        val homePlacements = remember(home) { placeTeam(home!!, isHome = true) }
        val awayPlacements = remember(away) { placeTeam(away!!, isHome = false) }
        Box(modifier = Modifier.height(pitchHeight)) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawPitch(size.width, size.height)
                awayPlacements.forEach { drawPlayer(it, textMeasurer, isHome = false) }
                homePlacements.forEach { drawPlayer(it, textMeasurer, isHome = true) }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(NameLabelBackground)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                // Two runs, not one concatenated string: a Latin name + dash +
                // digits in a single RTL Text can reorder.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamNameText(
                        name = fixture.away.displayName,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 10.5.sp,
                    )
                    Text(
                        text = " — ${away?.formation ?: ""}",
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(NameLabelBackground)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamNameText(
                        name = fixture.home.displayName,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 10.5.sp,
                    )
                    Text(
                        text = " — ${home?.formation ?: ""}",
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    TeamBenchCard(
        teamName = fixture.home.displayName,
        coach = home?.coach,
        substitutes = home?.substitutes,
        modifier = Modifier.padding(top = 12.dp),
    )
    TeamBenchCard(
        teamName = fixture.away.displayName,
        coach = away?.coach,
        substitutes = away?.substitutes,
        modifier = Modifier.padding(top = 12.dp),
    )
}

private data class PlayerPlacement(
    val player: V2PlayerDto,
    /** Fractions of the pitch width/height (0..1). */
    val x: Float,
    val y: Float,
    val isGoalkeeper: Boolean,
)

/**
 * Turns a team's starters into pitch positions from its formation string
 * (e.g. 4-2-3-1). The first line is the defence, the last is the attack;
 * lines between the first and last are midfield. When no formation string
 * exists, the position groups themselves are the lines.
 */
private fun placeTeam(lineup: V2TeamLineupDto, isHome: Boolean): List<PlayerPlacement> {
    val starters = lineup.starters
    if (starters.isEmpty()) return emptyList()
    val gk = starters.firstOrNull { it.positionId == 0 }
    val defs = starters.filter { it.positionId == 1 }
    val mids = starters.filter { it.positionId == 2 }
    val fwds = starters.filter { it.positionId == 3 }
    val formation = lineup.formation
        ?.split("-")
        ?.mapNotNull { it.trim().toIntOrNull() }
        ?.takeIf { it.isNotEmpty() && it.sum() == starters.size - 1 }

    // Lines from defence to attack, each a list of players.
    val lines: List<List<V2PlayerDto>> = if (formation != null && formation.size >= 2) {
        val groups = ArrayList<List<V2PlayerDto>>()
        var defIndex = 0
        var midIndex = 0
        var fwdIndex = 0
        formation.forEachIndexed { lineIndex, count ->
            when (lineIndex) {
                0 -> {
                    groups += defs.drop(defIndex).take(count)
                    defIndex += count
                }
                formation.lastIndex -> {
                    groups += fwds.drop(fwdIndex).take(count)
                    fwdIndex += count
                }
                else -> {
                    groups += mids.drop(midIndex).take(count)
                    midIndex += count
                }
            }
        }
        groups
    } else {
        listOf(defs, mids, fwds).filter { it.isNotEmpty() }
    }

    val out = ArrayList<PlayerPlacement>()
    // Goalkeeper at the team's own end.
    gk?.let { out += PlayerPlacement(it, 0.5f, if (isHome) 0.94f else 0.06f, isGoalkeeper = true) }
    // Lines spread between the goalkeeper and the halfway line.
    val lineCount = lines.size
    lines.forEachIndexed { lineIndex, players ->
        // Defence nearest the keeper, attack nearest the halfway line.
        val t = if (lineCount == 1) 0.5f else lineIndex.toFloat() / (lineCount - 1).toFloat()
        val y = if (isHome) 0.86f - t * 0.28f else 0.14f + t * 0.28f
        players.forEachIndexed { i, player ->
            val x = if (players.size == 1) {
                0.5f
            } else {
                0.10f + 0.80f * (i + 0.5f) / players.size
            }
            out += PlayerPlacement(player, x, y, isGoalkeeper = false)
        }
    }
    return out
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPitch(width: Float, height: Float) {
    // Mowing-band stripes.
    val bandCount = 10
    for (i in 0 until bandCount) {
        drawRect(
            color = if (i % 2 == 0) PitchGreenA else PitchGreenB,
            topLeft = Offset(0f, height * i / bandCount),
            size = Size(width, height / bandCount + 1f),
        )
    }
    val glow = Stroke(width = 5f)
    val line = Stroke(width = 2f)
    // Halfway line + centre circle (glow underneath, crisp line on top).
    drawLine(PitchLineGlow, Offset(0f, height / 2f), Offset(width, height / 2f), strokeWidth = 5f)
    drawLine(PitchLine, Offset(0f, height / 2f), Offset(width, height / 2f), strokeWidth = 2f)
    val centreR = width * 0.11f
    drawCircle(PitchLineGlow, radius = centreR, center = Offset(width / 2f, height / 2f), style = glow)
    drawCircle(PitchLine, radius = centreR, center = Offset(width / 2f, height / 2f), style = line)
    drawCircle(PitchLine, radius = 3f, center = Offset(width / 2f, height / 2f))
    // Penalty boxes at both ends.
    val boxW = width * 0.58f
    val boxH = height * 0.10f
    val sixW = width * 0.26f
    val sixH = height * 0.04f
    drawRect(PitchLine, topLeft = Offset((width - boxW) / 2f, 0f), size = Size(boxW, boxH), style = line)
    drawRect(PitchLine, topLeft = Offset((width - sixW) / 2f, 0f), size = Size(sixW, sixH), style = line)
    drawRect(
        PitchLine,
        topLeft = Offset((width - boxW) / 2f, height - boxH),
        size = Size(boxW, boxH),
        style = line,
    )
    drawRect(
        PitchLine,
        topLeft = Offset((width - sixW) / 2f, height - sixH),
        size = Size(sixW, sixH),
        style = line,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlayer(
    placement: PlayerPlacement,
    textMeasurer: TextMeasurer,
    isHome: Boolean,
) {
    val sizePx = 34.dp.toPx()
    val cx = placement.x * size.width
    val cy = placement.y * size.height
    val (top, bottom) = when {
        placement.isGoalkeeper -> JerseyGkTop to JerseyGkBottom
        isHome -> JerseyHomeTop to JerseyHomeBottom
        else -> JerseyAwayTop to JerseyAwayBottom
    }
    val numberColor = when {
        placement.isGoalkeeper -> Color(0xFF111111)
        isHome -> Color.White
        else -> Color(0xFFB3261E)
    }
    val shirt = shirtPath()
    translate(left = cx - sizePx / 2f, top = cy - sizePx / 2f) {
        scale(scaleX = sizePx / 48f, scaleY = sizePx / 48f) {
            drawPath(
                path = shirt,
                brush = Brush.linearGradient(
                    colors = listOf(top, bottom),
                    start = Offset(0f, 0f),
                    end = Offset(0f, 48f),
                ),
            )
            drawPath(path = shirt, color = Color.White.copy(alpha = 0.9f), style = Stroke(width = 1.6f))
        }
        // Shirt number, centred on the shirt body.
        val number = placement.player.shirtNumber.ifBlank { "" }
        if (number.isNotBlank()) {
            val measured = textMeasurer.measure(
                text = number,
                style = TextStyle(color = numberColor, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold),
            )
            drawText(
                textMeasurer = textMeasurer,
                text = number,
                topLeft = Offset(
                    (sizePx - measured.size.width) / 2f,
                    sizePx * 0.42f,
                ),
                style = TextStyle(color = numberColor, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold),
            )
        }
    }
    // Name pill under the shirt.
    val name = placement.player.name
    val measured = textMeasurer.measure(
        text = name,
        style = TextStyle(color = Color.White, fontSize = 9.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = (76.dp.toPx()).toInt()),
    )
    val labelW = measured.size.width + 10.dp.toPx()
    val labelH = measured.size.height + 4.dp.toPx()
    val labelLeft = (cx - labelW / 2f).coerceIn(0f, size.width - labelW)
    val labelTop = cy + sizePx / 2f + 2.dp.toPx()
    drawRoundRect(
        color = NameLabelBackground,
        topLeft = Offset(labelLeft, labelTop),
        size = Size(labelW, labelH),
        cornerRadius = CornerRadius(6.dp.toPx()),
    )
    drawText(
        textMeasurer = textMeasurer,
        text = name,
        topLeft = Offset(labelLeft + 5.dp.toPx(), labelTop + 2.dp.toPx()),
        style = TextStyle(color = Color.White, fontSize = 9.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = (76.dp.toPx()).toInt()),
    )
}

/** T-shirt silhouette in a 48×48 box (same shape as the approved mockup). */
private fun shirtPath(): Path = Path().apply {
    moveTo(17f, 5f)
    lineTo(8f, 9f)
    lineTo(3.5f, 19.5f)
    lineTo(11.5f, 22.5f)
    lineTo(11.5f, 43f)
    lineTo(36.5f, 43f)
    lineTo(36.5f, 22.5f)
    lineTo(44.5f, 19.5f)
    lineTo(40f, 9f)
    lineTo(31f, 5f)
    cubicTo(31f, 9.5f, 28f, 12f, 24f, 12f)
    cubicTo(20f, 12f, 17f, 9.5f, 17f, 5f)
    close()
}

@Composable
private fun TeamBenchCard(
    teamName: String,
    coach: String?,
    substitutes: List<V2PlayerDto>?,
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = teamName,
                color = palette.ink,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "سرمربی: ${coach ?: "—"}",
                color = palette.inkMuted,
                fontSize = 12.sp,
            )
        }
        Text(
            text = "تعویضی‌ها",
            color = palette.inkMuted,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
        )
        if (substitutes == null) {
            Text(
                text = "تعویضی‌ها برای این لیگ منتشر نمی‌شوند.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
            )
        } else if (substitutes.isEmpty()) {
            Text(
                text = "تعویضی‌ای ثبت نشده است.",
                color = palette.inkMuted,
                fontSize = 12.5.sp,
            )
        } else {
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            ) {
                substitutes.forEach { sub ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.background)
                            .border(1.dp, palette.hairline, RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(text = sub.name, color = palette.ink, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
