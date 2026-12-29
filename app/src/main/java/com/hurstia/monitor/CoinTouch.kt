package com.hurstia.monitor

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView

/**
 * Перенос плиток, как карточек ботов в Terminal: долгое нажатие поднимает плитку (вибрация, яркая рамка), дальше — вверх и вниз.
 * Закреплённые и остальные — два списка, поэтому плитка остаётся в своём. За краем списка он прокручивается сам (CoinList.dragging).
 */
class CoinTouch(
    private val list: CoinList,
    private val canMove: (Int) -> Boolean,
    private val sameGroup: (Int, Int) -> Boolean,
    private val move: (Int, Int) -> Unit,
    private val onLift: () -> Unit,
    private val onDrop: () -> Unit,
) : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {

    override fun getMovementFlags(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int =
        if (canMove(vh.bindingAdapterPosition)) super.getMovementFlags(rv, vh) else 0

    override fun canDropOver(rv: RecyclerView, current: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean =
        sameGroup(current.bindingAdapterPosition, target.bindingAdapterPosition)

    override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
        val from = vh.bindingAdapterPosition
        val to = target.bindingAdapterPosition
        if (!sameGroup(from, to)) return false
        move(from, to)
        return true
    }

    override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {}

    override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(vh, actionState)
        list.dragging = actionState == ItemTouchHelper.ACTION_STATE_DRAG
        if (actionState != ItemTouchHelper.ACTION_STATE_DRAG || vh == null) return
        onLift()
        lift(vh.itemView)
    }

    private fun lift(v: View) {
        // касание отменяем: иначе отпускание без движения открыло бы карточку монеты
        val t = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(t, t, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        v.dispatchTouchEvent(cancel)
        cancel.recycle()
        v.setOnTouchListener(null)              // эффект нажатия (Fmt.press) не должен сбросить размер; вернём в clearView
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        v.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start()
        v.setBackgroundResource(R.drawable.bg_tile_drag)
    }

    override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
        super.clearView(rv, vh)
        vh.itemView.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
        Fmt.press(vh.itemView, 0.98f)
        rv.post { onDrop() }                    // не из середины раскладки списка; фон плитке вернёт перерисовка
    }
}
