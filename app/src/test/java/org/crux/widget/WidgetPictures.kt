package org.crux.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import java.io.File

/** Something like a wallpaper, so that the edge of the card can be seen. */
private const val LIGHT_WALL = 0xFF9FB4C7.toInt()
private const val DARK_WALL = 0xFF2A3B4C.toInt()
private const val EDGE_DP = 12

internal val Context.isDark: Boolean
    get() = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES

internal fun Context.px(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

/** What a home screen tells about a widget of this height. */
internal fun roomOf(height: Int) =
    Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
    }

/**
 * [views] as a home screen lays them out in a card of [width] by [height] dp. On Android 12 and later Android itself
 * chooses among the layouts for different heights, so a picture shows the one a person would get.
 */
internal fun hostView(
    context: Context,
    views: RemoteViews,
    width: Int,
    height: Int,
): View {
    // On a phone it gets this from the window it is in.
    val frame = FrameLayout(context).apply { layoutDirection = context.resources.configuration.layoutDirection }
    val card = views.applyFor(context, frame, SizeF(width.toFloat(), height.toFloat()))
    frame.addView(card)
    frame.settle(context.px(width), context.px(height))
    return frame
}

/** The call that home screens make is hidden, and Robolectric's own frame for widgets leaves the size out. */
private fun RemoteViews.applyFor(
    context: Context,
    frame: ViewGroup,
    size: SizeF,
): View {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return apply(context, frame)
    val apply =
        RemoteViews::class.java.methods.single {
            it.name == "apply" && it.parameterTypes.size == 4 && it.parameterTypes.last() == SizeF::class.java
        }
    return apply.invoke(this, context, frame, null, size) as View
}

private fun View.settle(
    width: Int,
    height: Int,
) {
    measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
    layout(0, 0, width, height)
}

/** Saves [views], one below the other, as `build/screens/<name>.png`. */
internal fun saveWidgetPicture(
    context: Context,
    name: String,
    views: List<View>,
): File {
    val edge = context.px(EDGE_DP)
    val bitmap = Bitmap.createBitmap(views.maxOf { it.width } + 2 * edge, views.sumOf { it.height + edge } + edge, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(if (context.isDark) DARK_WALL else LIGHT_WALL)
    var top = edge
    views.forEach { view ->
        canvas.save()
        canvas.translate(edge.toFloat(), top.toFloat())
        view.draw(canvas)
        canvas.restore()
        top += view.height + edge
    }
    return File("build/screens", "$name.png").also { file ->
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** How well [text] can be read on [ground], by the WCAG formula. */
internal fun contrast(
    text: Int,
    ground: Int,
): Double {
    val (light, dark) = listOf(luminance(text), luminance(ground)).sortedDescending()
    return (light + 0.05) / (dark + 0.05)
}

private fun luminance(color: Int): Double = Color.luminance(color).toDouble()
