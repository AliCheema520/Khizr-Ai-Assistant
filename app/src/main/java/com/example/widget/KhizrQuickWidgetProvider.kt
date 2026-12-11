package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * Play-safe Home Screen Quick Widget providing instant shortcuts into
 * KHIZR Voice, AI Chat, Smart Auto, and Notes & To-Do.
 */
class KhizrQuickWidgetProvider : AppWidgetProvider() {

    companion object {
        const val EXTRA_WIDGET_ACTION = "com.example.extra.WIDGET_ACTION"
        const val ACTION_VOICE = "voice"
        const val ACTION_CHAT = "chat"
        const val ACTION_SMART = "smart_actions"
        const val ACTION_NOTES = "notes"
        const val ACTION_DASHBOARD = "dashboard"
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_khizr_quick).apply {
                setOnClickPendingIntent(
                    R.id.widget_root,
                    createLaunchPendingIntent(context, ACTION_DASHBOARD, 1000)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_voice,
                    createLaunchPendingIntent(context, ACTION_VOICE, 1001)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_chat,
                    createLaunchPendingIntent(context, ACTION_CHAT, 1002)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_smart,
                    createLaunchPendingIntent(context, ACTION_SMART, 1003)
                )
                setOnClickPendingIntent(
                    R.id.widget_btn_notes,
                    createLaunchPendingIntent(context, ACTION_NOTES, 1004)
                )
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    private fun createLaunchPendingIntent(
        context: Context,
        widgetAction: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.action.WIDGET_$widgetAction"
            putExtra(EXTRA_WIDGET_ACTION, widgetAction)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
