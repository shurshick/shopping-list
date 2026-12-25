package com.shoppinglist.mobile.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.google.gson.Gson
import com.shoppinglist.mobile.MainActivity
import com.shoppinglist.mobile.R
import com.shoppinglist.mobile.data.ShoppingListDto
import com.shoppinglist.mobile.data.local.AppPreferences
import com.shoppinglist.mobile.data.local.TokenStorage
import kotlinx.coroutines.*

class ShoppingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val current = revision
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = AppPreferences(app, Gson())
                val token = runCatching { TokenStorage(app).loadToken() }.getOrNull()
                val key = token?.let { cachedSessionKey(prefs.loadServerSettings().effectiveServerUrl, it) }
                val id = prefs.selectedListId
                val list = if (key != null && key == prefs.cachedSessionKey)
                    prefs.loadCachedLists().firstOrNull { it.id == id } else null
                val order = prefs.order(id)
                withContext(Dispatchers.Main) {
                    if (revision == current && id == prefs.selectedListId) render(app, key != null, list, order)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val OPEN = "com.shoppinglist.mobile.OPEN_WIDGET"
        private var revision = 0

        fun render(context: Context, signedIn: Boolean, list: ShoppingListDto?, order: List<Int>) {
            revision++
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ShoppingWidget::class.java))
            if (ids.isEmpty()) return
            val active = if (signedIn) list else null
            val items = orderedItems(active?.items.orEmpty(), order).filterNot { it.is_checked }
            val views = RemoteViews(context.packageName, R.layout.shopping_widget)
            views.setTextViewText(R.id.widget_title, active?.name ?: "Покупки")
            views.setTextViewText(R.id.widget_status, when {
                !signedIn -> "Войдите в приложение"
                active == null -> "Выберите список"
                active.items.isEmpty() -> "Список пуст"
                items.isEmpty() -> "Всё куплено"
                else -> "Осталось: ${items.size} из ${active.items.size}"
            })
            views.setTextViewText(R.id.widget_items, items.take(6).joinToString("\n") {
                val name = it.name.replace('\n', ' ').take(48)
                if (it.quantity.isBlank()) "○  $name" else "○  $name  ·  ${it.quantity.take(18)}"
            })
            val intent = Intent(context, MainActivity::class.java).setAction(OPEN)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            manager.updateAppWidget(ids, views)
        }
    }
}
