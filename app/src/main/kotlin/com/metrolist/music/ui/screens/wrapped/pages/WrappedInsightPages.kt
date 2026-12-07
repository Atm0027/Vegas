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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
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
import com.metrolist.music.ui.screens.wrapped.ListeningAge
import com.metrolist.music.ui.screens.wrapped.WrappedInsights
import com.metrolist.music.ui.screens.wrapped.components.AnimatedBackground
import com.metrolist.music.ui.screens.wrapped.components.ShapeType
import com.metrolist.music.ui.theme.bbh_bartle
import kotlinx.coroutines.delay
import java.time.LocalTime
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
private fun dayPartVerdict(part: DayPart): String = stringResource(
    when (part) {
        DayPart.MADRUGADA -> R.string.wrapped_clock_verdict_early
        DayPart.MANANA -> R.string.wrapped_clock_verdict_morning
        DayPart.TARDE -> R.string.wrapped_clock_verdict_afternoon
        DayPart.NOCHE -> R.string.wrapped_clock_verdict_night
    }
)

internal fun hourLabel(hour: Int): String =
    LocalTime.of(hour, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** «Tu reloj musical»: barras por hora (solo las horas con música y su entorno) y tu hora punta. Basado en MetrolistGroup/Metrolist@3b8e05bff. */
@Composable
fun WrappedClockScreen(insights: WrappedInsights, isVisible: Boolean) {
    val visible = rememberRevealed(isVisible)
    val hours = remember(insights.minutesByHour) { WrappedInsights.listeningWindow(insights.minutesByHour) }
    val max = (insights.minutesByHour.maxOrNull() ?: 0L).coerceAtLeast(1L)
    // Una etiqueta cada pocas barras, para que no se pisen.
    val labelStep = ((hours.size + 7) / 8).coerceAtLeast(1)
    Box(Modifier.fillMaxSize()) {
        AnimatedBackground(elementCount = 20, shapeTypes = listOf(ShapeType.Circle))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Reveal(visible, 0) { PageTitle(stringResource(R.string.wrapped_clock_title)) }
            Spacer(Modifier.height(24.dp))
            val top = insights.topHour
            if (top == null) {
                Text(stringResource(R.string.wrapped_no_data), color = Color.White)
            } else {
                Reveal(visible, 1) {
                    Text(
                        text = stringResource(R.string.wrapped_peak_hour, hourLabel(top)),
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                        color = Accent,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Reveal(visible, 2) {
                    Text(
                        text = dayPartVerdict(DayPart.of(top)),
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(28.dp))
                Row(
                    Modifier.fillMaxWidth().height(200.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    hours.forEachIndexed { index, hour ->
                        val minutes = insights.minutesByHour[hour]
                        val progress = remember { Animatable(0f) }
                        LaunchedEffect(visible) {
                            if (visible) {
                                delay(500L + index * 40L)
                                progress.animateTo(minutes.toFloat() / max, tween(900, easing = FastOutSlowInEasing))
                            }
                        }
                        Box(
                            Modifier.weight(1f)
                                .fillMaxHeight(if (minutes > 0) (progress.value * 0.95f).coerceAtLeast(0.02f) else 0.01f)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(if (hour == top) Accent else Color.White.copy(alpha = 0.45f))
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    hours.forEachIndexed { index, hour ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (index % labelStep == 0) {
                                Text(
                                    text = hour.toString(),
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.wrapContentWidth(unbounded = true),
                                )
                            }
                        }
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

/** «Tu edad musical». Basado en MetrolistGroup/Metrolist@922a2d8e3. */
@Composable
fun WrappedListeningAgeScreen(listeningAge: ListeningAge?, isVisible: Boolean) {
    val visible = rememberRevealed(isVisible)
    Box(Modifier.fillMaxSize()) {
        AnimatedBackground(elementCount = 22, shapeTypes = listOf(ShapeType.Circle, ShapeType.Line))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Reveal(visible, 0) { PageTitle(stringResource(R.string.wrapped_listening_age_title)) }
            Spacer(Modifier.height(24.dp))
            if (listeningAge == null) {
                Text(stringResource(R.string.wrapped_no_data), color = Color.White)
            } else {
                Box(
                    Modifier.size(180.dp).clip(CircleShape).background(Accent),
                    contentAlignment = Alignment.Center,
                ) {
                    val animated = remember { Animatable(0f) }
                    LaunchedEffect(visible) {
                        if (visible) animated.animateTo(listeningAge.age.toFloat(), tween(1500, easing = FastOutSlowInEasing))
                    }
                    Text(
                        text = animated.value.toInt().toString(),
                        fontFamily = bbh_bartle,
                        fontSize = 80.sp,
                        color = Color.Black,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(28.dp))
                Reveal(visible, 1) {
                    Text(
                        text = stringResource(R.string.wrapped_listening_age_headline, listeningAge.age),
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Reveal(visible, 2) {
                    Text(
                        text = stringResource(R.string.wrapped_listening_age_detail, listeningAge.averageYear, listeningAge.decade),
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        color = Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
