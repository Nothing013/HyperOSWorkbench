package com.hyperos.workbench.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.transition.TransitionManager
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hyperos.workbench.R
import com.hyperos.workbench.databinding.ActivityWorkbenchBinding
import com.hyperos.workbench.display.WorkbenchDisplayManager
import com.hyperos.workbench.display.WorkbenchSessionManager
import com.hyperos.workbench.model.LaunchableApp
import com.hyperos.workbench.model.WorkbenchLayoutMode
import com.hyperos.workbench.model.WorkbenchSlot
import java.util.Collections

class WorkbenchActivity : AppCompatActivity(), SurfaceHolder.Callback {

    private lateinit var binding: ActivityWorkbenchBinding
    private lateinit var displayManager: WorkbenchDisplayManager

    private val slots: MutableList<WorkbenchSlot>
        get() = WorkbenchSessionManager.slots

    private var activeSlotId: String?
        get() = WorkbenchSessionManager.activeSlotId
        set(value) {
            WorkbenchSessionManager.activeSlotId = value
        }

    private var layoutMode: WorkbenchLayoutMode
        get() = WorkbenchSessionManager.layoutMode
        set(value) {
            WorkbenchSessionManager.layoutMode = value
        }

    private var surfaceReady = false

    private lateinit var topAdapter: TopSlotAdapter
    private lateinit var sidebarAdapter: SidebarSlotAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWorkbenchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        displayManager = WorkbenchSessionManager.getDisplayManager(this)
        setupRecyclerViews()
        setupSurfaceTouchForwarding()
        setupButtons()
        updateLayoutVisibility()
        updateEmptyState()
    }

    private fun setupRecyclerViews() {
        topAdapter = TopSlotAdapter(
            slots = slots,
            getActiveId = { activeSlotId },
            onClick = { switchToSlot(it) },
            onLongClick = { anchor, slot -> showSlotMenu(anchor, slot) }
        )
        sidebarAdapter = SidebarSlotAdapter(
            slots = slots,
            getActiveId = { activeSlotId },
            onClick = { switchToSlot(it) },
            onLongClick = { anchor, slot -> showSlotMenu(anchor, slot) }
        )

        binding.rvTopSlots.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.rvTopSlots.adapter = topAdapter

        binding.rvSidebarSlots.layoutManager =
            LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)
        binding.rvSidebarSlots.adapter = sidebarAdapter

        attachDragReorder(binding.rvTopSlots, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT)
        attachDragReorder(binding.rvSidebarSlots, ItemTouchHelper.UP or ItemTouchHelper.DOWN)
    }

    private fun attachDragReorder(recyclerView: RecyclerView, dragDirs: Int) {
        val helper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(dragDirs, 0) {
            override fun onMove(
                rv: RecyclerView,
                vh: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = vh.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from in slots.indices && to in slots.indices) {
                    Collections.swap(slots, from, to)
                    topAdapter.notifyDataSetChanged()
                    sidebarAdapter.notifyDataSetChanged()
                    return true
                }
                return false
            }

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {}
        })
        helper.attachToRecyclerView(recyclerView)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSurfaceTouchForwarding() {
        binding.appSurfaceView.holder.addCallback(this)
        binding.appSurfaceView.setOnTouchListener { v, event ->
            val active = slots.firstOrNull { it.id == activeSlotId } ?: return@setOnTouchListener false
            displayManager.forwardTouchEvent(active, event, v.width, v.height)
            true
        }
    }

    private fun setupButtons() {
        binding.btnAddTop.setOnClickListener { showAppPicker(replaceActive = false) }
        binding.btnAddSidebar.setOnClickListener { showAppPicker(replaceActive = false) }
        binding.btnEmptyAdd.setOnClickListener { showAppPicker(replaceActive = false) }
        binding.btnWindowMenu.setOnClickListener { showWindowMenu(it) }
    }

    private fun showWindowMenu(anchor: View) {
        val active = slots.firstOrNull { it.id == activeSlotId }
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, R.string.menu_switch_fullscreen)
        popup.menu.add(0, 2, 1, R.string.menu_switch_layout)
        popup.menu.add(0, 3, 2, R.string.menu_replace_app)
        popup.menu.add(0, 4, 3, R.string.menu_close_app)

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    active?.let { popOutSlotToFullScreen(it) }
                    true
                }
                2 -> {
                    toggleLayoutMode()
                    true
                }
                3 -> {
                    showAppPicker(replaceActive = true)
                    true
                }
                4 -> {
                    active?.let { closeSlot(it) }
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun showSlotMenu(anchor: View, slot: WorkbenchSlot) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(
            0,
            1,
            0,
            if (slot.isPinned) R.string.menu_unpin_app else R.string.menu_pin_app
        )
        popup.menu.add(0, 2, 1, R.string.menu_close_app)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    slot.isPinned = !slot.isPinned
                    notifyAdapters()
                    true
                }
                2 -> {
                    if (!slot.isPinned) closeSlot(slot)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun toggleLayoutMode() {
        TransitionManager.beginDelayedTransition(binding.root as ViewGroup)
        layoutMode = if (layoutMode == WorkbenchLayoutMode.TOP_STRIP) {
            WorkbenchLayoutMode.LEFT_SIDEBAR
        } else {
            WorkbenchLayoutMode.TOP_STRIP
        }
        updateLayoutVisibility()
    }

    private fun updateLayoutVisibility() {
        val isTop = layoutMode == WorkbenchLayoutMode.TOP_STRIP
        binding.topStripContainer.visibility = if (isTop) View.VISIBLE else View.GONE
        binding.leftSidebarContainer.visibility = if (isTop) View.GONE else View.VISIBLE
    }

    private fun showAppPicker(replaceActive: Boolean) {
        val apps = displayManager.queryLaunchableApps()
        val rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@WorkbenchActivity)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (replaceActive) R.string.menu_replace_app else R.string.add_app_hint)
            .setView(rv)
            .create()

        rv.adapter = AppPickerAdapter(apps) { app ->
            dialog.dismiss()
            if (replaceActive) {
                replaceActiveSlot(app)
            } else {
                addSlot(app)
            }
        }
        dialog.show()
    }

    private fun addSlot(app: LaunchableApp) {
        val w = binding.appSurfaceView.width.takeIf { it > 0 } ?: 1080
        val h = binding.appSurfaceView.height.takeIf { it > 0 } ?: 1800
        val dpi = resources.displayMetrics.densityDpi

        // Detach previous active slot surface & snapshot its thumbnail
        val previous = slots.firstOrNull { it.id == activeSlotId }
        if (previous != null) {
            displayManager.captureThumbnail(binding.appSurfaceView) { bmp ->
                previous.thumbnail = bmp
                notifyAdapters()
            }
            displayManager.attachSurface(previous, null, w, h, dpi)
        }

        val surface = if (surfaceReady) binding.appSurfaceView.holder.surface else null
        val newSlot = displayManager.createSlot(app, w, h, dpi, surface)
        slots.add(newSlot)
        activeSlotId = newSlot.id
        notifyAdapters()
        updateEmptyState()
    }

    private fun replaceActiveSlot(app: LaunchableApp) {
        val current = slots.firstOrNull { it.id == activeSlotId }
        if (current != null) {
            closeSlot(current)
        }
        addSlot(app)
    }

    private fun switchToSlot(target: WorkbenchSlot) {
        if (target.id == activeSlotId) return
        val w = binding.appSurfaceView.width.takeIf { it > 0 } ?: 1080
        val h = binding.appSurfaceView.height.takeIf { it > 0 } ?: 1800
        val dpi = resources.displayMetrics.densityDpi

        val previous = slots.firstOrNull { it.id == activeSlotId }
        if (previous != null) {
            displayManager.captureThumbnail(binding.appSurfaceView) { bmp ->
                previous.thumbnail = bmp
                notifyAdapters()
            }
            displayManager.attachSurface(previous, null, w, h, dpi)
        }

        activeSlotId = target.id
        if (surfaceReady) {
            displayManager.attachSurface(target, binding.appSurfaceView.holder.surface, w, h, dpi)
        }
        notifyAdapters()
    }

    private fun popOutSlotToFullScreen(slot: WorkbenchSlot) {
        val wasActive = slot.id == activeSlotId
        slots.remove(slot)
        displayManager.migrateSlotToDefaultDisplay(slot)
        if (wasActive) {
            val next = slots.lastOrNull()
            activeSlotId = next?.id
            if (next != null && surfaceReady) {
                displayManager.attachSurface(
                    next,
                    binding.appSurfaceView.holder.surface,
                    binding.appSurfaceView.width,
                    binding.appSurfaceView.height,
                    resources.displayMetrics.densityDpi
                )
            }
        }
        notifyAdapters()
        updateEmptyState()
    }

    private fun closeSlot(slot: WorkbenchSlot) {
        val wasActive = slot.id == activeSlotId
        slots.remove(slot)
        displayManager.releaseSlot(slot)
        if (wasActive) {
            val next = slots.lastOrNull()
            activeSlotId = next?.id
            if (next != null && surfaceReady) {
                val w = binding.appSurfaceView.width
                val h = binding.appSurfaceView.height
                displayManager.attachSurface(
                    next,
                    binding.appSurfaceView.holder.surface,
                    w,
                    h,
                    resources.displayMetrics.densityDpi
                )
            }
        }
        notifyAdapters()
        updateEmptyState()
    }

    private fun notifyAdapters() {
        topAdapter.notifyDataSetChanged()
        sidebarAdapter.notifyDataSetChanged()
    }

    private fun updateEmptyState() {
        val hasActive = slots.isNotEmpty()
        binding.emptyStateContainer.visibility = if (hasActive) View.GONE else View.VISIBLE
        binding.btnWindowMenu.visibility = if (hasActive) View.VISIBLE else View.GONE
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        val active = slots.firstOrNull { it.id == activeSlotId } ?: return
        displayManager.attachSurface(
            active,
            holder.surface,
            binding.appSurfaceView.width,
            binding.appSurfaceView.height,
            resources.displayMetrics.densityDpi
        )
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val active = slots.firstOrNull { it.id == activeSlotId } ?: return
        displayManager.attachSurface(active, holder.surface, width, height, resources.displayMetrics.densityDpi)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        val active = slots.firstOrNull { it.id == activeSlotId } ?: return
        displayManager.attachSurface(active, null, 0, 0, resources.displayMetrics.densityDpi)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Keep VirtualDisplays alive in WorkbenchSessionManager; only detach our Surface.
        val active = slots.firstOrNull { it.id == activeSlotId } ?: return
        displayManager.attachSurface(active, null, 0, 0, resources.displayMetrics.densityDpi)
    }
}
