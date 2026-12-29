package com.artus.finanzas

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class FinanceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val EXTRA_TIPO = "extra_tipo_operacion"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, FinanceWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun buildQuickAddIntent(
            context: Context,
            tipo: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, QuickAddActivity::class.java).apply {
                putExtra(EXTRA_TIPO, tipo)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_finanzas)

            views.setOnClickPendingIntent(
                R.id.btn_widget_variable,
                buildQuickAddIntent(context, "Gastos Variables", 101)
            )
            views.setOnClickPendingIntent(
                R.id.btn_widget_fijo,
                buildQuickAddIntent(context, "Gastos Fijos", 102)
            )
            views.setOnClickPendingIntent(
                R.id.btn_widget_ingreso,
                buildQuickAddIntent(context, "Ingresos", 103)
            )
            views.setOnClickPendingIntent(
                R.id.btn_widget_ahorro,
                buildQuickAddIntent(context, "Ahorros", 104)
            )

            // Tapping the widget title opens settings/sync
            val settingsIntent = Intent(context, MainActivity::class.java)
            val settingsPending = PendingIntent.getActivity(
                context,
                200,
                settingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_title, settingsPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
