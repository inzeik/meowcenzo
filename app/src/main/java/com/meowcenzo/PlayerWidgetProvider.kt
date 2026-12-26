package com.meowcenzo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.meowcenzo.data.Track
import com.meowcenzo.ui.components.loadAlbumArt
import com.meowcenzo.ui.theme.Accent

/** Home screen widget: cover, title, artist, controls and the songs coming up next. */
class PlayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = PlayerWidget.build(context)
        appWidgetIds.forEach { manager.updateAppWidget(it, views) }
        manager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_list)
    }
}

/** Keeps the widget in step with playback. PlaybackService and the ViewModel call into this. */
object PlayerWidget {
    class Row(val index: Int, val title: String, val artist: String)

    private class Item(val path: String, val title: String, val artist: String)

    private class Data(
        val title: String = "",
        val artist: String = "",
        val playing: Boolean = false,
        val active: Boolean = false,
        val path: String? = null
    )

    @Volatile private var data = Data()
    @Volatile private var queue: List<Item> = emptyList()
    @Volatile private var art: Bitmap? = null
    @Volatile private var artPath: String? = null

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun update(context: Context, title: String, artist: String, playing: Boolean, path: String?) {
        val app = context.applicationContext
        data = Data(title, artist, playing, active = true, path = path)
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

    /** Tells the widget which songs are in the queue, so it can list what comes next. */
    fun setQueue(context: Context, tracks: List<Track>) {
        queue = tracks.map { Item(it.path, it.title, it.artist) }
        refresh(context.applicationContext)
    }

    fun clear(context: Context) {
        data = Data()
        queue = emptyList()
        art = null
        artPath = null
        refresh(context.applicationContext)
    }

    /** The songs after the current one. Each row keeps its position in the queue. */
    fun upNext(): List<Row> {
        val items = queue
        val current = items.indexOfFirst { it.path == data.path }
        if (!data.active || current < 0) return emptyList()
        return items.drop(current + 1).take(100)
            .mapIndexed { i, item -> Row(current + 1 + i, item.title, item.artist) }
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
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
    }

    internal fun build(context: Context): RemoteViews {
        val d = data
        val accent = Accent.toArgb()
        val views = RemoteViews(context.packageName, R.layout.widget_player)
        views.setTextViewText(R.id.widget_title, if (d.active) d.title else "Meowcenzo")
        views.setTextViewText(R.id.widget_artist, if (d.active) d.artist else "Tap to open")
        views.setTextColor(R.id.widget_label, accent)
        views.setTextColor(R.id.widget_next_label, accent)
        views.setInt(R.id.widget_play, "setBackgroundColor", accent)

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

        // The song list. Rows fill in their own queue position when tapped.
        views.setRemoteAdapter(R.id.widget_list, Intent(context, PlayerWidgetService::class.java))
        views.setEmptyView(R.id.widget_list, R.id.widget_empty)
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        views.setPendingIntentTemplate(
            R.id.widget_list,
            PendingIntent.getService(
                context, 10,
                Intent(context, PlaybackService::class.java).setAction(PlaybackService.ACTION_PLAY_INDEX),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable
            )
        )
        return views
    }
}