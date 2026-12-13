package com.hyperos.workbench.model

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.hardware.display.VirtualDisplay

enum class WorkbenchLayoutMode {
    TOP_STRIP,
    LEFT_SIDEBAR
}

data class WorkbenchSlot(
    val id: String,
    var packageName: String,
    var label: String,
    var icon: Drawable?,
    var isPinned: Boolean = false,
    var displayId: Int = -1,
    var virtualDisplay: VirtualDisplay? = null,
    var thumbnail: Bitmap? = null
)

data class LaunchableApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable
)
