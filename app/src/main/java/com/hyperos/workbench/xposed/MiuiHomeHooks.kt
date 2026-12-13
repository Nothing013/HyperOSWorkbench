package com.hyperos.workbench.xposed

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

/**
 * Hooks for HyperOS Launcher (com.miui.home) to keep Recents integration clean.
 */
object MiuiHomeHooks {

    fun init(classLoader: ClassLoader) {
        hookTaskViewLabel(classLoader)
    }

    private fun hookTaskViewLabel(classLoader: ClassLoader) {
        // HyperOS Launcher TaskViewHeader / RecentTaskItem hooks are optional;
        // WorkbenchActivity already uses android:label="Hyper Workbench" and singleTask affinity.
        try {
            val taskKeyClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.shared.recents.model.Task\$TaskKey",
                classLoader
            ) ?: return

            XposedBridge.hookAllConstructors(taskKeyClass, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    // Hook point reserved for custom HyperOS Recents stacked-preview badge
                }
            })
        } catch (t: Throwable) {
            XposedBridge.log("[${WorkbenchXposedEntry.TAG}] MiuiHomeHooks optional hook skipped: $t")
        }
    }
}
