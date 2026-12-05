package com.footballai.app.v2.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.footballai.app.core.Formatters
import com.footballai.app.v2.V2Dates
import com.footballai.app.v2.data.V2MatchAnalysis
import com.footballai.app.v2.theme.LocalV2Palette

private enum class MatchPage(val labelFa: String) {
    PREDICTION("پیش‌بینی"),
    REASONS("دلایل"),
    LINEUPS("ترکیب"),
    TABLE("جدول"),
    STATS("آمار"),
}

/** Percent as Persian digits, e.g. 0.46 -> «۴۶٪». */
fun pctFa(probability: Double): String =
    Formatters.localizeDigits("%.0f".format(probability * 100.0), "fa") + "٪"

/** A number with Persian digits and the given decimals. */
fun numFa(value: Double, decimals: Int = 1): String =
    Formatters.localizeDigits("%.${decimals}f".format(value), "fa")

fun intFa(value: Int): String = Formatters.localizeDigits(value.toString(), "fa")

/** Localizes the digits of a text value (e.g. an event minute "45+3"). */
fun intFa(value: String): String = Formatters.localizeDigits(value, "fa")

/**
 * Slice 3: the match page (spec step 1). Five swipeable sub-pages under one
 * tab bar; the floating bottom bar is hidden while this page is open.
 *
 * Swipe is implemented with a drag gesture + AnimatedContent slide (no pager
 * dependency in the app module): in RTL, dragging left moves to the next
 * sub-page, matching the tab order.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MatchScreen(
    analysis: V2MatchAnalysis,
    onBack: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val palette = LocalV2Palette.current
    val fixture = analysis.fixture
    var pageIndex by remember { mutableStateOf(0) }
    var totalDrag by remember { mutableFloatStateOf(0f) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val pages = MatchPage.entries

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = palette.inkMuted,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamNameText(
                        name = fixture.home.displayName,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = " – ",
                        color = palette.inkMuted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    TeamNameText(
                        name = fixture.away.displayName,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Text(
                    text = analysis.league.nameFa + " — " +
                        (V2Dates.parseInstant(fixture.kickoffUtc)?.let { V2Dates.fullDayFa(V2Dates.localDate(it)) } ?: ""),
                    color = palette.inkMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onSettingsClick, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "تنظیمات",
                    tint = palette.inkMuted,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            pages.forEachIndexed { index, page ->
                val selected = index == pageIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable { pageIndex = index },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = page.labelFa,
                            color = if (selected) palette.accentText else palette.inkMuted,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (selected) palette.accent else palette.background),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(pageIndex, isRtl) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val threshold = 120f
                            val next = when {
                                totalDrag < -threshold -> if (isRtl) pageIndex + 1 else pageIndex - 1
                                totalDrag > threshold -> if (isRtl) pageIndex - 1 else pageIndex + 1
                                else -> pageIndex
                            }
                            pageIndex = next.coerceIn(0, pages.lastIndex)
                            totalDrag = 0f
                        },
                        onDragCancel = { totalDrag = 0f },
                        onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                    )
                },
        ) {
            AnimatedContent(
                targetState = pageIndex,
                transitionSpec = {
                    val forward = targetState > initialState
                    // In RTL, the next page enters from the left.
                    val enterFromLeft = if (isRtl) forward else !forward
                    val enter = if (enterFromLeft) {
                        slideInHorizontally(animationSpec = tween(250)) { -it } + fadeIn(tween(250))
                    } else {
                        slideInHorizontally(animationSpec = tween(250)) { it } + fadeIn(tween(250))
                    }
                    val exit = if (enterFromLeft) {
                        slideOutHorizontally(animationSpec = tween(250)) { it } + fadeOut(tween(250))
                    } else {
                        slideOutHorizontally(animationSpec = tween(250)) { -it } + fadeOut(tween(250))
                    }
                    enter togetherWith exit
                },
                label = "match-page",
            ) { index ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
                ) {
                    when (pages[index]) {
                        MatchPage.PREDICTION -> MatchPredictionPage(analysis)
                        MatchPage.REASONS -> MatchReasonsPage(analysis)
                        MatchPage.LINEUPS -> MatchLineupsPage(analysis)
                        MatchPage.TABLE -> MatchTablePage(analysis)
                        MatchPage.STATS -> MatchStatsPage(analysis)
                    }
                }
            }
        }
    }
}
