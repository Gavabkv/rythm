package com.example.pulse.ui

import com.example.pulse.R

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import com.example.pulse.ui.theme.PulseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Потолок высоты скриншота: длинный список сплитов не должен ронять процесс по OOM. */
private const val MAX_SCREENSHOT_HEIGHT_PX = 8192

fun snapshotView(view: View): Bitmap? {
    if (view.width <= 0 || view.height <= 0) return null
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    view.draw(Canvas(bitmap))
    return bitmap
}

suspend fun renderDetailPage(
    activity: ComponentActivity,
    widthPx: Int,
    content: @Composable () -> Unit
): Bitmap = withContext(Dispatchers.Main) {
    val view = ComposeView(activity)
    view.setContent {
        PulseTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                content()
            }
        }
    }
    // Без окна ComposeView не компонуется и меряется нулевой высотой,
    // поэтому временно вешаем его в контент активности с прозрачностью 0.
    val host = FrameLayout(activity).apply {
        alpha = 0f
        // Невидимый хост не должен попадать в дерево доступности поверх живого UI.
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    val root = activity.findViewById<ViewGroup>(android.R.id.content)
        ?: error(activity.getString(R.string.no_root_view))
    root.addView(host, ViewGroup.LayoutParams(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT))
    host.addView(view, ViewGroup.LayoutParams(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT))
    try {
        val widthSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        var attempts = 0
        while (true) {
            view.measure(widthSpec, heightSpec)
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            if (view.measuredHeight > 0 || attempts >= 100) break
            attempts++
            delay(10)
        }
        val full = Bitmap.createBitmap(
            view.measuredWidth,
            view.measuredHeight,
            Bitmap.Config.ARGB_8888
        )
        view.draw(Canvas(full))
        if (full.height <= MAX_SCREENSHOT_HEIGHT_PX) {
            full
        } else {
            val scale = MAX_SCREENSHOT_HEIGHT_PX.toFloat() / full.height
            val scaled = Bitmap.createScaledBitmap(
                full,
                (full.width * scale).toInt().coerceAtLeast(1),
                MAX_SCREENSHOT_HEIGHT_PX,
                true
            )
            full.recycle()
            scaled
        }
    } finally {
        root.removeView(host)
    }
}

fun savePngToGallery(context: Context, bitmap: Bitmap, displayName: String): Boolean {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + context.getString(R.string.app_name))
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val collection = if (Build.VERSION.SDK_INT >= 29) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    val uri = resolver.insert(collection, values) ?: return false
    return try {
        val written = resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: false
        if (!written) {
            resolver.delete(uri, null, null)
            return false
        }
        if (Build.VERSION.SDK_INT >= 29) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        true
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        false
    }
}