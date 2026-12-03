/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.music.R
import com.metrolist.music.ui.screens.wrapped.DayPart
import com.metrolist.music.ui.screens.wrapped.WrappedInsights
import com.metrolist.music.ui.screens.wrapped.components.AnimatedBackground
import com.metrolist.music.ui.screens.wrapped.components.ShapeType
import com.metrolist.music.ui.theme.bbh_bartle
import kotlinx.coroutines.delay
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val Accent = Color(0xFF1ED760)

@Composable
private fun rememberRevealed(isVisible: Boolean): Boolean {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(isVisible) {
        if (isVisible) {
            delay(200)
            visible = true
        }
    }
    return visible
}

@Composable
private fun Reveal(visible: Boolean, order: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(700, delayMillis = order * 250)) +
            slideInVertically(tween(700, delayMillis = order * 250)) { it / 3 },
    ) { content() }
}

@Composable
private fun PageTitle(text: String) {
    Text(
        text = text,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun BigNumber(value: Long, isVisible: Boolean) {
    val animated = remember { Animatable(0f) }
    LaunchedEffect(isVisible, value) {
        if (isVisible && value > 0) {
            animated.animateTo(value.toFloat(), tween(1500, easing = FastOutSlowInEasing))
        }
    }
    Text(
        text = animated.value.toLong().toString(),
        fontFamily = bbh_bartle,
        fontSize = 96.sp,
        color = Accent,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}

internal fun monthName(month: Int, style: TextStyle = TextStyle.FULL_STANDALONE): String =
    Month.of(month).getDisplayName(style, Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

@Composable
fun WrappedTopDayScreen(insights: WrappedInsights, isVisible: Boolean) {
    val visible = rememberRevealed(isVisible)
    Box(Modifier.fillMaxSize()) {
        AnimatedBackground(elementCount = 18, shapeTypes = listOf(ShapeType.Rect))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Reveal(visible, 0) { PageTitle(stringResource(R.string.wrapped_top_day_title)) }
            Spacer(Modifier.height(24.dp))
            val day = insights.topDay
            if (day == null) {
                Text(stringResource(R.string.wrapped_no_data), color = Color.White)
            } else {
                Reveal(visible, 1) {
                    Text(
                        text = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
                        fontSize = 26.sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(16.dp))
                BigNumber(insights.topDayMinutes, visible)
                Reveal(visible, 2) {
                    Text(
                        text = stringResource(R.string.wrapped_top_day_minutes),
                        fontSize = 18.sp,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun dayPartLabel(part: DayPart): String = stringResource(
    when (part) {
        DayPart.MADRUGADA -> R.string.wrapped_daypart_early
        DayPart.MANANA -> R.string.wrapped_daypart_morning
        DayPart.TARDE -> R.string.wrapped_daypart_afternoon
        DayPart.NOCHE -> R.string.wrapped_daypart_night
    }
)

@Composable
private fun dayPartVerdict(part: DayPart): String = stringResource(
    when (part) {
        DayPart.MADRUGADA -> R.string.wrapped_clock_verdict_early
        DayPart.MANANA -> R.string.wrapped_clock_verdict_morning
        DayPart.TARDE -> R.string.wrapped_clock_verdict_afternoon
        DayPart.NOCHE -> R.string.wrapped_clock_verdict_night
    }
)

@Composable
private fun HorizontalBar(label: String, minutes: Long, fraction: Float, highlighted: Boolean, visible: Boolean) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible, fraction) {
        if (visible) progress.animateTo(fraction, tween(1200, easing = FastOutSlowInEasing))
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal)
            Text(stringResource(R.string.wrapped_artist_listening_time, minutes), color = Color.White.copy(alpha = 0.7f))
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(progress.value.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (highlighted) Accent else Color.White.copy(alpha = 0.6f))
            )
        }
    }
}

@Composable
fun WrappedClockScreen(insights: WrappedInsights, isVisible: Boolean) {
    val visible = rememberRevealed(isVisible)
    val max = (insights.minutesByDayPart.values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Box(Modifier.fillMaxSize()) {
        AnimatedBackground(elementCount = 20, shapeTypes = listOf(ShapeType.Circle))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Reveal(visible, 0) { PageTitle(stringResource(R.string.wrapped_clock_title)) }
            Spacer(Modifier.height(24.dp))
            val top = insights.topDayPart
            if (top == null) {
                Text(stringResource(R.string.wrapped_no_data), color = Color.White)
            } else {
                Reveal(visible, 1) {
                    Text(
                        text = dayPartVerdict(top),
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        color = Accent,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(24.dp))
                DayPart.entries.forEachIndexed { index, part ->
                    Reveal(visible, 2 + index) {
                        val minutes = insights.minutesByDayPart[part] ?: 0L
                        HorizontalBar(
                            label = dayPartLabel(part),
                            minutes = minutes,
                            fraction = minutes.toFloat() / max,
                            highlighted = part == top,
                            visible = visible,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WrappedMonthsScreen(insights: WrappedInsights, isVisible: Boolean) {
    val visible = rememberRevealed(isVisible)
    val max = (insights.minutesByMonth.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Box(Modifier.fillMaxSize()) {
        AnimatedBackground(elementCount = 15, shapeTypes = listOf(ShapeType.Line))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Reveal(visible, 0) { PageTitle(stringResource(R.string.wrapped_months_title)) }
            Spacer(Modifier.height(32.dp))
            Row(
                Modifier.fillMaxWidth().height(220.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                insights.minutesByMonth.forEachIndexed { index, minutes ->
                    val progress = remember { Animatable(0f) }
                    LaunchedEffect(visible) {
                        if (visible) {
                            delay(300L + index * 60L)
                            progress.animateTo(minutes.toFloat() / max, tween(900, easing = FastOutSlowInEasing))
                        }
                    }
                    val highlighted = insights.topMonth == index + 1
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .fillMaxHeight((progress.value * 0.88f).coerceAtLeast(0.01f))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (highlighted) Accent else Color.White.copy(alpha = 0.5f))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            monthName(index + 1, TextStyle.NARROW_STANDALONE),
                            color = Color.White,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            val top = insights.topMonth
            if (top != null) {
                Reveal(visible, 2) {
                    Text(
                        text = stringResource(R.string.wrapped_top_month, monthName(top), insights.minutesByMonth[top - 1]),
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun WrappedStreakScreen(insights: WrappedInsights, isVisible: Boolean) {
    val visible = rememberRevealed(isVisible)
    Box(Modifier.fillMaxSize()) {
        AnimatedBackground(elementCount = 25, shapeTypes = listOf(ShapeType.Circle, ShapeType.Rect))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Reveal(visible, 0) { PageTitle(stringResource(R.string.wrapped_streak_title)) }
            Spacer(Modifier.height(16.dp))
            BigNumber(insights.longestStreakDays.toLong(), visible)
            Reveal(visible, 1) {
                Text(
                    stringResource(R.string.wrapped_streak_days),
                    fontSize = 20.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(32.dp))
            Reveal(visible, 2) {
                Text(
                    stringResource(R.string.wrapped_active_days, insights.activeDays),
                    fontSize = 18.sp,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
