package hu.csalad.messenger.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import hu.csalad.messenger.MainActivity
import hu.csalad.messenger.R

/** „Család” widget: az ikon és az olvasatlanok száma. A képét minden kezdőképernyő frissíti. */
class FamilyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        draw(context)
    }

    companion object {
        fun component(context: Context) = ComponentName(context, FamilyWidget::class.java)

        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(component(context))

        fun draw(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.widget_csalad)
            val icon = HomeBadge.widgetIcon(context)
            if (icon != null) views.setImageViewBitmap(R.id.widget_icon, icon)
            val open = PendingIntent.getActivity(
                context,
                20,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
        }
    }
}
