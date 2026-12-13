package com.hyperos.workbench.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.hyperos.workbench.ui.WorkbenchActivity

/**
 * Optional floating edge handle service that lets the user summon HyperOS Workbench
 * from any screen.
 */
class WorkbenchEdgeService : Service() {

    private var windowManager: WindowManager? = null
    private var handleView: View? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        if (Settings.canDrawOverlays(this)) {
            attachEdgeHandle()
        }
    }

    private fun startForegroundNotification() {
        val channelId = "workbench_edge_channel"
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            channelId,
            "Workbench Edge Handle",
            NotificationManager.IMPORTANCE_MIN
        )
        nm.createNotificationChannel(channel)

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Hyper Workbench")
            .setContentText("Edge handle active")
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .build()

        startForeground(1001, notification)
    }

    private fun attachEdgeHandle() {
        windowManager = getSystemService(WindowManager::class.java)
        val density = resources.displayMetrics.density
        val widthPx = (6 * density).toInt()
        val heightPx = (96 * density).toInt()

        val view = View(this).apply {
            background = GradientDrawable().apply {
                setColor(0x99FFFFFF.toInt())
                cornerRadius = 12 * density
            }
            setOnClickListener {
                val intent = Intent(this@WorkbenchEdgeService, WorkbenchActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
        }

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = (2 * density).toInt()
        }

        runCatching {
            windowManager?.addView(view, params)
            handleView = view
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handleView?.let { runCatching { windowManager?.removeView(it) } }
        handleView = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
