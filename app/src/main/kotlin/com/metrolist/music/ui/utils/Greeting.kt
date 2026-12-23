/**
 * Vegas: greeting at the top of the home screen.
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.utils

import androidx.annotation.StringRes
import com.metrolist.music.R

@StringRes
fun greetingFor(hour: Int): Int =
    when (hour) {
        in 6..12 -> R.string.good_morning
        in 13..20 -> R.string.good_afternoon
        else -> R.string.good_evening
    }
