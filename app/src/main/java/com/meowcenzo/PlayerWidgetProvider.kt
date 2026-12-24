package com.meowcenzo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.meowcenzo.ui.components.loadAlbumArt

/** Home screen widget: cover, title, artist and previous / play / next buttons. */
class PlayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = PlayerWidget.build(context)
        appWidgetIds.forEach { manager.updateAppWidget(it, views) }
    }
}

/** Keeps the widget in step with playback. PlaybackService calls update() and clear(). */
object PlayerWidget {
    private class Data(
        val title: String = "",
        val artist: String = "",
        val playing: Boolean = false,
        val active: Boolean = false
    )

    @Volatile private var data = Data()
    @Volatile private var art: Bitmap? = null
    @Volatile private var artPath: String? = null

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun update(context: Context, title: String, artist: String, playing: Boolean, path: String?) {
        val app = context.applicationContext
        data = Data(title, artist, playing, active = true)
        if (path != artPath) {
            artPath = path
            art = null
            // Decode the cover off the main thread, then refresh again.
            Thread {
                val cover = path?.let { runCatching { loadAlbumArt(it) }.getOrNull() }?.let(::shrink)
                if (artPath == path) {
                    art = cover
                    refresh(app)
                }
            }.start()
        }
        refresh(app)
    }

    fun clear(context: Context) {
        data = Data()
        art = null
        artPath = null
        refresh(context.applicationContext)
    }

    private fun shrink(bitmap: Bitmap): Bitmap {
        val scale = 200f / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1f) return bitmap
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, PlayerWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = build(context)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    internal fun build(context: Context): RemoteViews {
        val d = data
        val views = RemoteViews(context.packageName, R.layout.widget_player)
        views.setTextViewText(R.id.widget_title, if (d.active) d.title else "Meowcenzo")
        views.setTextViewText(R.id.widget_artist, if (d.active) d.artist else "Tap to open")

        val cover = art
        if (cover != null) views.setImageViewBitmap(R.id.widget_art, cover)
        else views.setImageViewResource(R.id.widget_art, R.mipmap.ic_launcher)
        views.setImageViewResource(
            R.id.widget_play,
            if (d.playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            FLAGS
        )
        views.setOnClickPendingIntent(R.id.widget_root, open)
        views.setOnClickPendingIntent(R.id.widget_art, open)

        // With nothing playing there is no player to control, so the buttons open the app.
        fun control(viewId: Int, action: String, code: Int) {
            val pending = if (d.active) {
                PendingIntent.getService(
                    context, code, Intent(context, PlaybackService::class.java).setAction(action), FLAGS
                )
            } else open
            views.setOnClickPendingIntent(viewId, pending)
        }
        control(R.id.widget_prev, PlaybackService.ACTION_PREV, 1)
        control(R.id.widget_play, PlaybackService.ACTION_TOGGLE, 2)
        control(R.id.widget_next, PlaybackService.ACTION_NEXT, 3)
        return views
    }
}