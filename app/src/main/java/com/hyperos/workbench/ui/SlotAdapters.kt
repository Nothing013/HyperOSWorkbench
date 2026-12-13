package com.hyperos.workbench.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.hyperos.workbench.R
import com.hyperos.workbench.model.LaunchableApp
import com.hyperos.workbench.model.WorkbenchSlot

class TopSlotAdapter(
    private val slots: List<WorkbenchSlot>,
    private val getActiveId: () -> String?,
    private val onClick: (WorkbenchSlot) -> Unit,
    private val onLongClick: (View, WorkbenchSlot) -> Unit
) : RecyclerView.Adapter<TopSlotAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val ivThumbnail: ImageView = view.findViewById(R.id.ivThumbnail)
        val ivAppIcon: ImageView = view.findViewById(R.id.ivAppIcon)
        val ivPinBadge: ImageView = view.findViewById(R.id.ivPinBadge)
        val vActiveBorder: View = view.findViewById(R.id.vActiveBorder)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_top_slot, parent, false)
        return Holder(v)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val slot = slots[position]
        holder.ivAppIcon.setImageDrawable(slot.icon)
        if (slot.thumbnail != null) {
            holder.ivThumbnail.setImageBitmap(slot.thumbnail)
        } else {
            holder.ivThumbnail.setImageDrawable(null)
            holder.ivThumbnail.setBackgroundColor(0xFF262B40.toInt())
        }
        holder.ivPinBadge.visibility = if (slot.isPinned) View.VISIBLE else View.GONE
        holder.vActiveBorder.visibility = if (slot.id == getActiveId()) View.VISIBLE else View.GONE

        holder.itemView.setOnClickListener { onClick(slot) }
        holder.itemView.setOnLongClickListener {
            onLongClick(it, slot)
            true
        }
    }

    override fun getItemCount(): Int = slots.size
}

class SidebarSlotAdapter(
    private val slots: List<WorkbenchSlot>,
    private val getActiveId: () -> String?,
    private val onClick: (WorkbenchSlot) -> Unit,
    private val onLongClick: (View, WorkbenchSlot) -> Unit
) : RecyclerView.Adapter<SidebarSlotAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val ivAppIcon: ImageView = view.findViewById(R.id.ivAppIcon)
        val ivPinBadge: ImageView = view.findViewById(R.id.ivPinBadge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_sidebar_slot, parent, false)
        return Holder(v)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val slot = slots[position]
        holder.ivAppIcon.setImageDrawable(slot.icon)
        holder.ivPinBadge.visibility = if (slot.isPinned) View.VISIBLE else View.GONE
        holder.itemView.alpha = if (slot.id == getActiveId()) 1.0f else 0.65f

        holder.itemView.setOnClickListener { onClick(slot) }
        holder.itemView.setOnLongClickListener {
            onLongClick(it, slot)
            true
        }
    }

    override fun getItemCount(): Int = slots.size
}

class AppPickerAdapter(
    private val apps: List<LaunchableApp>,
    private val onPick: (LaunchableApp) -> Unit
) : RecyclerView.Adapter<AppPickerAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val ivIcon: ImageView = view.findViewById(R.id.ivIcon)
        val tvLabel: TextView = view.findViewById(R.id.tvLabel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app_picker, parent, false)
        return Holder(v)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val app = apps[position]
        holder.ivIcon.setImageDrawable(app.icon)
        holder.tvLabel.text = app.label
        holder.itemView.setOnClickListener { onPick(app) }
    }

    override fun getItemCount(): Int = apps.size
}
