package com.meowcenzo

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/** Supplies the "up next" rows for the widget's song list. */
class PlayerWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val context: Context) : RemoteViewsFactory {
        private var rows: List<PlayerWidget.Row> = emptyList()

        override fun onCreate() {}
        override fun onDataSetChanged() { rows = PlayerWidget.upNext() }
        override fun onDestroy() {}
        override fun getCount() = rows.size

        override fun getViewAt(position: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_row)
            val row = rows.getOrNull(position) ?: return views
            views.setTextViewText(R.id.row_title, row.title)
            views.setTextViewText(R.id.row_artist, row.artist)
            views.setOnClickFillInIntent(
                R.id.row_root,
                Intent().putExtra(PlaybackService.EXTRA_INDEX, row.index)
            )
            return views
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
    }
}