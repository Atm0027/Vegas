/**
 * Vegas desktop: picks the theme seed and the background colours from the current artwork, like
 * extractThemeColor() on the phone.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.score.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What an artwork gives the interface: the theme's seed and the window's background. */
data class ArtworkColors(val seed: Color = DefaultThemeColor, val backdrop: BackdropColors = BackdropColors.Default)

@Composable
fun rememberArtworkColors(url: String?, enabled: Boolean, loader: ImageLoader): ArtworkColors {
    var colors by remember { mutableStateOf(ArtworkColors()) }
    LaunchedEffect(url, enabled) {
        colors = if (!enabled || url == null) ArtworkColors() else artworkColors(url, loader) ?: ArtworkColors()
    }
    return colors
}

internal suspend fun artworkColors(url: String, loader: ImageLoader): ArtworkColors? =
    withContext(Dispatchers.Default) {
        val request = ImageRequest.Builder(PlatformContext.INSTANCE).data(url).size(64).build()
        val bitmap = (loader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
        val pixels = IntArray(bitmap.width * bitmap.height)
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) pixels[y * bitmap.width + x] = bitmap.getColor(x, y)
        ArtworkColors(seedFromPixels(pixels), backdropFromPixels(pixels))
    }

/** Most suitable theme colour in the pixels (Material's scoring), or Vegas red for colourless artwork. */
internal fun seedFromPixels(pixels: IntArray): Color =
    Color(Score.score(QuantizerCelebi.quantize(pixels, 128), 1, DefaultThemeColor.toArgb(), true).first())
