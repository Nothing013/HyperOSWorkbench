package com.hyperos.workbench.xposed

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Main LSPosed entrypoint for HyperOS Workbench.
 * Scopes: android (system_server), com.android.systemui, com.miui.home.
 */
class WorkbenchXposedEntry : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        when (lpparam.packageName) {
            "android" -> {
                if (lpparam.processName == "android") {
                    XposedBridge.log("[$TAG] Hooking system_server")
                    SystemServerHooks.init(lpparam.classLoader)
                }
            }
            "com.miui.home" -> {
                XposedBridge.log("[$TAG] Hooking HyperOS Launcher (com.miui.home)")
                MiuiHomeHooks.init(lpparam.classLoader)
            }
            "com.android.systemui" -> {
                XposedBridge.log("[$TAG] Loaded in SystemUI")
            }
        }
    }

    companion object {
        const val TAG = "HyperWorkbench"
        const val VIRTUAL_DISPLAY_PREFIX = "HyperWorkbench_"
        const val ACTION_INJECT_TOUCH = "com.hyperos.workbench.ACTION_INJECT_TOUCH"
        const val ACTION_REGISTER_DISPLAY = "com.hyperos.workbench.ACTION_REGISTER_DISPLAY"
        const val ACTION_UNREGISTER_DISPLAY = "com.hyperos.workbench.ACTION_UNREGISTER_DISPLAY"
        const val ACTION_MIGRATE_TO_DEFAULT = "com.hyperos.workbench.ACTION_MIGRATE_TO_DEFAULT"
    }
}
