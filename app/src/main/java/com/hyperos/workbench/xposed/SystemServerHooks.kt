package com.hyperos.workbench.xposed

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.input.InputManager
import android.os.Build
import android.view.InputEvent
import android.view.MotionEvent
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.Collections

/**
 * system_server hooks for HyperOS 4 (Android 17):
 * 1. Marks HyperWorkbench_* virtual displays as trusted so apps render and accept input.
 * 2. Hides child tasks on Workbench virtual displays from Android Recents so only the unified
 *    Hyper Workbench card appears.
 * 3. Bridges MotionEvent touch injection onto specific virtual display IDs.
 */
object SystemServerHooks {

    private val workbenchDisplayIds: MutableSet<Int> =
        Collections.synchronizedSet(HashSet())

    private var receiverRegistered = false

    fun init(classLoader: ClassLoader) {
        hookVirtualDisplayCreation(classLoader)
        hookRecentTasks(classLoader)
        hookSystemReady(classLoader)
    }

    private fun hookVirtualDisplayCreation(classLoader: ClassLoader) {
        try {
            val dmsClass = XposedHelpers.findClass(
                "com.android.server.display.DisplayManagerService",
                classLoader
            )
            XposedBridge.hookAllMethods(dmsClass, "createVirtualDisplayInternal", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    // VirtualDisplayConfig is typically arg 2 or 3 depending on Android version
                    for (arg in param.args) {
                        if (arg != null && arg.javaClass.name == "android.hardware.display.VirtualDisplayConfig") {
                            val name = runCatching {
                                XposedHelpers.callMethod(arg, "getName") as? String
                            }.getOrNull()
                            if (name != null && name.startsWith(WorkbenchXposedEntry.VIRTUAL_DISPLAY_PREFIX)) {
                                // Ensure VIRTUAL_DISPLAY_FLAG_TRUSTED (1 << 10 = 1024) is set
                                val currentFlags = runCatching {
                                    XposedHelpers.callMethod(arg, "getFlags") as Int
                                }.getOrDefault(0)
                                val trustedFlag = 1 shl 10
                                if ((currentFlags and trustedFlag) == 0) {
                                    runCatching {
                                        XposedHelpers.setIntField(arg, "mFlags", currentFlags or trustedFlag)
                                    }
                                }
                            }
                        }
                    }
                }
            })
        } catch (t: Throwable) {
            XposedBridge.log("[${WorkbenchXposedEntry.TAG}] hookVirtualDisplayCreation failed: $t")
        }
    }

    private fun hookRecentTasks(classLoader: ClassLoader) {
        try {
            val recentTasksClass = XposedHelpers.findClass(
                "com.android.server.wm.RecentTasks",
                classLoader
            )
            XposedBridge.hookAllMethods(recentTasksClass, "isVisibleRecentTask", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val task = param.args.firstOrNull() ?: return
                    val displayId = runCatching {
                        XposedHelpers.callMethod(task, "getDisplayId") as Int
                    }.getOrDefault(0)
                    if (displayId != 0 && workbenchDisplayIds.contains(displayId)) {
                        param.result = false
                    }
                }
            })
        } catch (t: Throwable) {
            XposedBridge.log("[${WorkbenchXposedEntry.TAG}] hookRecentTasks failed: $t")
        }
    }

    private var atmsInstance: Any? = null

    private fun hookSystemReady(classLoader: ClassLoader) {
        try {
            val amsClass = XposedHelpers.findClass(
                "com.android.server.am.ActivityManagerService",
                classLoader
            )
            XposedBridge.hookAllMethods(amsClass, "systemReady", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (receiverRegistered) return
                    val context = runCatching {
                        XposedHelpers.getObjectField(param.thisObject, "mContext") as? Context
                    }.getOrNull() ?: return

                    atmsInstance = runCatching {
                        XposedHelpers.getObjectField(param.thisObject, "mActivityTaskManager")
                    }.getOrNull()

                    registerBridgeReceiver(context)
                    receiverRegistered = true
                }
            })
        } catch (t: Throwable) {
            XposedBridge.log("[${WorkbenchXposedEntry.TAG}] hookSystemReady failed: $t")
        }
    }

    private fun registerBridgeReceiver(context: Context) {
        val filter = IntentFilter().apply {
            addAction(WorkbenchXposedEntry.ACTION_INJECT_TOUCH)
            addAction(WorkbenchXposedEntry.ACTION_REGISTER_DISPLAY)
            addAction(WorkbenchXposedEntry.ACTION_UNREGISTER_DISPLAY)
            addAction(WorkbenchXposedEntry.ACTION_MIGRATE_TO_DEFAULT)
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    WorkbenchXposedEntry.ACTION_REGISTER_DISPLAY -> {
                        val displayId = intent.getIntExtra("displayId", -1)
                        if (displayId > 0) workbenchDisplayIds.add(displayId)
                    }
                    WorkbenchXposedEntry.ACTION_UNREGISTER_DISPLAY -> {
                        val displayId = intent.getIntExtra("displayId", -1)
                        workbenchDisplayIds.remove(displayId)
                    }
                    WorkbenchXposedEntry.ACTION_MIGRATE_TO_DEFAULT -> {
                        val displayId = intent.getIntExtra("displayId", -1)
                        if (displayId > 0) {
                            workbenchDisplayIds.remove(displayId)
                            migrateDisplayTasksToDefault(displayId)
                        }
                    }
                    WorkbenchXposedEntry.ACTION_INJECT_TOUCH -> {
                        val displayId = intent.getIntExtra("displayId", -1)
                        val event = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra("event", MotionEvent::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra("event")
                        }
                        if (displayId > 0 && event != null) {
                            injectToDisplay(ctx, displayId, event)
                        }
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
    }

    private fun migrateDisplayTasksToDefault(sourceDisplayId: Int) {
        val atms = atmsInstance ?: return
        try {
            val tasks = XposedHelpers.callMethod(atms, "getTasks", 30) as? List<*> ?: return
            for (taskInfo in tasks) {
                if (taskInfo == null) continue
                val taskDisplayId = runCatching {
                    XposedHelpers.getIntField(taskInfo, "displayId")
                }.getOrDefault(0)
                if (taskDisplayId == sourceDisplayId) {
                    val taskId = XposedHelpers.getIntField(taskInfo, "taskId")
                    XposedHelpers.callMethod(
                        atms,
                        "moveRootTaskToDisplay",
                        taskId,
                        android.view.Display.DEFAULT_DISPLAY,
                        true
                    )
                }
            }
        } catch (t: Throwable) {
            XposedBridge.log("[${WorkbenchXposedEntry.TAG}] migrateDisplayTasksToDefault error: $t")
        }
    }

    private fun injectToDisplay(context: Context, displayId: Int, event: MotionEvent) {
        try {
            XposedHelpers.callMethod(event, "setDisplayId", displayId)
            val im = context.getSystemService(Context.INPUT_SERVICE) as? InputManager ?: return
            // INJECT_INPUT_EVENT_MODE_ASYNC = 0
            XposedHelpers.callMethod(
                im,
                "injectInputEvent",
                event as InputEvent,
                0
            )
        } catch (t: Throwable) {
            XposedBridge.log("[${WorkbenchXposedEntry.TAG}] injectToDisplay error: $t")
        }
    }
}
