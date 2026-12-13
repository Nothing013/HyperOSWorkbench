package com.hyperos.workbench.display

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import com.hyperos.workbench.model.LaunchableApp
import com.hyperos.workbench.model.WorkbenchSlot
import com.hyperos.workbench.xposed.WorkbenchXposedEntry
import java.util.UUID

/**
 * Manages VirtualDisplays for each Workbench app slot, launches apps onto their assigned
 * displayId, captures live thumbnails, and forwards touch input to system_server.
 */
class WorkbenchDisplayManager(private val context: Context) {

    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val mainHandler = Handler(Looper.getMainLooper())

    fun queryLaunchableApps(): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        return resolved
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                LaunchableApp(
                    packageName = info.activityInfo.packageName,
                    activityName = info.activityInfo.name,
                    label = info.loadLabel(pm).toString(),
                    icon = info.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun createSlot(app: LaunchableApp, width: Int, height: Int, densityDpi: Int, surface: Surface?): WorkbenchSlot {
        val id = UUID.randomUUID().toString().take(8)
        val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY

        val vd: VirtualDisplay? = runCatching {
            displayManager.createVirtualDisplay(
                "${WorkbenchXposedEntry.VIRTUAL_DISPLAY_PREFIX}$id",
                width.coerceAtLeast(360),
                height.coerceAtLeast(640),
                densityDpi.coerceAtLeast(160),
                surface,
                flags
            )
        }.getOrNull()

        val displayId = vd?.display?.displayId ?: -1
        if (displayId > 0) {
            registerDisplayWithSystemServer(displayId)
            launchAppOnDisplay(app.packageName, displayId)
        }

        return WorkbenchSlot(
            id = id,
            packageName = app.packageName,
            label = app.label,
            icon = app.icon,
            isPinned = false,
            displayId = displayId,
            virtualDisplay = vd
        )
    }

    fun attachSurface(slot: WorkbenchSlot, surface: Surface?, width: Int, height: Int, densityDpi: Int) {
        val vd = slot.virtualDisplay ?: return
        vd.surface = surface
        if (surface != null && width > 0 && height > 0) {
            vd.resize(width, height, densityDpi)
        }
    }

    fun launchAppOnDisplay(packageName: String, displayId: Int) {
        if (displayId <= 0) return
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        val options = ActivityOptions.makeBasic().apply {
            launchDisplayId = displayId
        }
        runCatching {
            context.startActivity(launchIntent, options.toBundle())
        }
    }

    fun migrateSlotToDefaultDisplay(slot: WorkbenchSlot) {
        if (slot.displayId > 0) {
            context.sendBroadcast(
                Intent(WorkbenchXposedEntry.ACTION_MIGRATE_TO_DEFAULT)
                    .putExtra("displayId", slot.displayId)
            )
            runCatching { slot.virtualDisplay?.release() }
            slot.virtualDisplay = null
        } else {
            launchFullScreen(slot.packageName)
        }
    }

    fun launchFullScreen(packageName: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic().apply {
            launchDisplayId = android.view.Display.DEFAULT_DISPLAY
        }
        runCatching {
            context.startActivity(launchIntent, options.toBundle())
        }
    }

    fun forwardTouchEvent(slot: WorkbenchSlot, event: MotionEvent, viewWidth: Int, viewHeight: Int) {
        if (slot.displayId <= 0 || viewWidth <= 0 || viewHeight <= 0) return
        val vd = slot.virtualDisplay ?: return
        val displayWidth = vd.display?.mode?.physicalWidth ?: viewWidth
        val displayHeight = vd.display?.mode?.physicalHeight ?: viewHeight

        val scaledX = event.x * (displayWidth.toFloat() / viewWidth.toFloat())
        val scaledY = event.y * (displayHeight.toFloat() / viewHeight.toFloat())

        val copy = MotionEvent.obtain(event)
        copy.setLocation(scaledX, scaledY)

        val intent = Intent(WorkbenchXposedEntry.ACTION_INJECT_TOUCH).apply {
            putExtra("displayId", slot.displayId)
            putExtra("event", copy)
        }
        context.sendBroadcast(intent)
        copy.recycle()
    }

    fun captureThumbnail(surfaceView: SurfaceView, onCaptured: (Bitmap?) -> Unit) {
        if (surfaceView.width <= 0 || surfaceView.height <= 0 || !surfaceView.holder.surface.isValid) {
            onCaptured(null)
            return
        }
        val bitmap = Bitmap.createBitmap(
            (surfaceView.width / 3).coerceAtLeast(120),
            (surfaceView.height / 3).coerceAtLeast(180),
            Bitmap.Config.ARGB_8888
        )
        runCatching {
            PixelCopy.request(surfaceView, bitmap, { result ->
                if (result == PixelCopy.SUCCESS) {
                    onCaptured(bitmap)
                } else {
                    bitmap.recycle()
                    onCaptured(null)
                }
            }, mainHandler)
        }.onFailure {
            bitmap.recycle()
            onCaptured(null)
        }
    }

    fun releaseSlot(slot: WorkbenchSlot) {
        if (slot.displayId > 0) {
            unregisterDisplayWithSystemServer(slot.displayId)
        }
        runCatching {
            slot.virtualDisplay?.release()
        }
        slot.virtualDisplay = null
        slot.thumbnail?.recycle()
        slot.thumbnail = null
    }

    private fun registerDisplayWithSystemServer(displayId: Int) {
        context.sendBroadcast(
            Intent(WorkbenchXposedEntry.ACTION_REGISTER_DISPLAY).putExtra("displayId", displayId)
        )
    }

    private fun unregisterDisplayWithSystemServer(displayId: Int) {
        context.sendBroadcast(
            Intent(WorkbenchXposedEntry.ACTION_UNREGISTER_DISPLAY).putExtra("displayId", displayId)
        )
    }
}
