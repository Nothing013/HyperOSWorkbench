package com.hyperos.workbench.display

import android.content.Context
import com.hyperos.workbench.model.WorkbenchLayoutMode
import com.hyperos.workbench.model.WorkbenchSlot

/**
 * Persistent session holder so VirtualDisplays and running apps survive
 * WorkbenchActivity exits, Home presses, and Recents switches.
 */
object WorkbenchSessionManager {

    val slots = mutableListOf<WorkbenchSlot>()
    var activeSlotId: String? = null
    var layoutMode: WorkbenchLayoutMode = WorkbenchLayoutMode.TOP_STRIP

    private var displayManager: WorkbenchDisplayManager? = null

    fun getDisplayManager(context: Context): WorkbenchDisplayManager {
        return displayManager ?: WorkbenchDisplayManager(context.applicationContext).also {
            displayManager = it
        }
    }

    fun releaseAll(context: Context) {
        val dm = getDisplayManager(context)
        slots.forEach { dm.releaseSlot(it) }
        slots.clear()
        activeSlotId = null
    }
}
