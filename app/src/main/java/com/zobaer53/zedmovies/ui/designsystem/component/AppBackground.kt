package com.zobaer53.zedmovies.ui.designsystem.component

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import com.zobaer53.zedmovies.ui.designsystem.theme.zedMoviesTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The app-wide background: the chosen [resource] cropped to fill the screen, under a veil of the
 * theme's primary color so text drawn straight on it stays readable. Changes cross-fade. Draw it
 * edge to edge behind the screens, which must then keep their own backgrounds transparent.
 */
@Composable
fun zedMoviesAppBackground(@DrawableRes resource: Int, modifier: Modifier = Modifier) {
    val baseColor by animateColorAsState(zedMoviesTheme.colors.primary, label = "backgroundBase")
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(baseColor)) {
        // Decoded for the screen's size whatever the orientation, so rotating doesn't reload it.
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val targetSize = IntSize(minOf(width, height), maxOf(width, height))
        val image = rememberAppBackgroundImage(resource = resource, targetSize = targetSize)
        Crossfade(
            targetState = image,
            animationSpec = tween(durationMillis = BackgroundFadeMillis),
            label = "background"
        ) { current ->
            if (current != null) {
                Image(
                    modifier = Modifier.fillMaxSize(),
                    painter = current.painter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop
                )
            }
        }
        val veilColor by animateColorAsState(
            zedMoviesTheme.colors.primary.copy(alpha = BackgroundVeilAlpha),
            label = "backgroundVeil"
        )
        Box(modifier = Modifier.fillMaxSize().background(veilColor))
    }
}

/** A decoded background, keyed by its resource so a cross-fade only runs when it changes. */
@Immutable
class AppBackgroundImage internal constructor(
    @DrawableRes val resource: Int,
    val painter: Painter
) {
    override fun equals(other: Any?) = other is AppBackgroundImage && other.resource == resource
    override fun hashCode() = resource
}

/**
 * Decodes [resource] off the main thread, subsampled to the smallest size that still covers
 * [targetSize] (pass a thumbnail's size for a picker). Null until the first image is ready; while
 * another resource loads, the previous image stays.
 */
@Composable
fun rememberAppBackgroundImage(
    @DrawableRes resource: Int,
    targetSize: IntSize
): AppBackgroundImage? {
    val resources = LocalContext.current.resources
    val image by produceState<AppBackgroundImage?>(null, resources, resource, targetSize) {
        value = withContext(Dispatchers.IO) {
            AppBackgroundImage(resource, loadBackgroundPainter(resources, resource, targetSize))
        }
    }
    return image
}

private fun loadBackgroundPainter(
    resources: Resources,
    @DrawableRes resource: Int,
    targetSize: IntSize
): Painter {
    val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inScaled = false
    }
    BitmapFactory.decodeResource(resources, resource, bounds)
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, targetSize)
        }
        BitmapFactory.decodeResource(resources, resource, options)
            ?.let { return BitmapPainter(it.asImageBitmap()) }
    }
    // Not a bitmap (e.g. an XML shape): draw the drawable itself.
    return DrawablePainter(checkNotNull(ResourcesCompat.getDrawable(resources, resource, null)))
}

/** The largest power of two that keeps the image at least as large as [target] (Crop). */
private fun sampleSize(width: Int, height: Int, target: IntSize): Int {
    if (target.width <= 0 || target.height <= 0) return 1
    var sampleSize = 1
    while (width / (sampleSize * 2) >= target.width && height / (sampleSize * 2) >= target.height) {
        sampleSize *= 2
    }
    return sampleSize
}

private class DrawablePainter(private val drawable: Drawable) : Painter() {
    override val intrinsicSize: Size =
        if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
            Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())
        } else {
            Size.Unspecified
        }

    override fun DrawScope.onDraw() {
        drawIntoCanvas { canvas ->
            drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawable.draw(canvas.nativeCanvas)
        }
    }
}

private const val BackgroundFadeMillis = 600

/** Strength of the primary-color veil over the image (0 = image only, 1 = plain color). */
private const val BackgroundVeilAlpha = 0.45f
