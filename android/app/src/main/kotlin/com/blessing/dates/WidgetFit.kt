package com.blessing.dates

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextClock
import android.widget.TextView

/**
 * Whether a widget's views fit a cell, measured with the phone's own font and
 * font size: every part inside the widget and every word whole (not cut, not
 * "…"). HomeWidgets.build uses it to step the text down until a layout fits
 * the smallest cell it can be given, so a big phone font or the widget's own
 * 130% never cuts a word; WidgetFitTest proves it over every launcher size.
 *
 * It is a measurement, never a guess: the same layout the launcher inflates,
 * laid out at the cell's size. Never throws; anything unexpected counts as a
 * fit, so a measuring problem can only leave the text as chosen.
 */
internal object WidgetFit {

    fun fits(context: Context, views: RemoteViews, wDp: Float, hDp: Float): Boolean = try {
        val d = context.resources.displayMetrics.density
        val root = views.apply(context, FrameLayout(context))
        fillClocks(root, android.text.format.DateFormat.is24HourFormat(context))
        val pw = (wDp * d).toInt()
        val ph = (hDp * d).toInt()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, pw, ph)
        problems(root, pw, ph).isEmpty()
    } catch (_: Throwable) {
        true
    }

    /**
     * A TextClock shows its time only once attached to a window: give it the
     * widest it can show (two-digit hour, AM/PM), so the room is kept for it.
     */
    fun fillClocks(v: View, h24: Boolean) {
        if (v is TextClock) {
            v.text = when {
                v.id == R.id.ampm -> if (h24) "" else "PM"
                h24 -> "23:59"
                else -> "12:59"
            }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) fillClocks(v.getChildAt(i), h24)
    }

    /** What does not fit, in words (empty when everything does). The test reports these. */
    fun problems(root: View, pw: Int, ph: Int): List<String> {
        val bad = mutableListOf<String>()
        val d = root.resources.displayMetrics.density
        fun id(v: View) = if (v.id > 0) runCatching { v.resources.getResourceEntryName(v.id) }.getOrDefault("?") else v.javaClass.simpleName
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v !== root && v.width > 0 && v.height > 0) {
                val r = Rect()
                v.getDrawingRect(r)
                (root as ViewGroup).offsetDescendantRectToMyCoords(v, r)
                if (r.left < -1 || r.top < -1 || r.right > pw + 1 || r.bottom > ph + 1) {
                    bad += "${id(v)} out of the widget $r"
                }
            }
            // A negative margin is deliberate (the big date's optical edge): it
            // may reach past its parent, never past the widget (checked above).
            val p = v.parent as? ViewGroup
            val lp = v.layoutParams as? ViewGroup.MarginLayoutParams
            val pulled = lp != null && minOf(lp.leftMargin, lp.topMargin, lp.rightMargin, lp.bottomMargin) < 0
            if (!pulled && v !== root && p != null && v.width > 0 &&
                (v.left < -1 || v.top < -1 || v.right > p.width + 1 || v.bottom > p.height + 1)
            ) {
                bad += "${id(v)} cut by its parent ${id(p)}"
            }
            if (v is TextView && v.text.isNotEmpty() && v.width > 0) {
                val l = v.layout
                val roomW = v.width - v.totalPaddingLeft - v.totalPaddingRight
                val roomH = v.height - v.totalPaddingTop - v.totalPaddingBottom
                if (l != null && l.lineCount > 0) {
                    val widest = (0 until l.lineCount).maxOf { l.getLineWidth(it) }
                    val ellipsised = (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 }
                    // A word drawn in mixed sizes ("17 days", the unit smaller)
                    // is measured by its line instead: one paint cannot size it.
                    val spanned = v.text is android.text.Spanned
                    val words = v.text.toString().split(' ', '\n').filter { it.isNotEmpty() }
                    val wordTooWide = !spanned && words.any { v.paint.measureText(it) > roomW + 1 }
                    val lines = minOf(l.lineCount, v.maxLines)
                    val textH = l.getLineBottom(lines - 1) - l.getLineTop(0)
                    // Figures alone have no descender: the descent may overhang.
                    val figures = v.text.all { it.isDigit() || it == ':' || it == ' ' }
                    val inkH = textH - (if (figures) v.paint.fontMetrics.descent else 0f)
                    val why = when {
                        ellipsised -> "ellipsised"
                        wordTooWide -> "a word wider than its box"
                        l.lineCount > v.maxLines -> "more lines than it may show"
                        widest > roomW + 1 -> "wider than its box"
                        inkH > roomH + 2 -> "taller than its box"
                        else -> null
                    }
                    if (why != null) {
                        bad += "${id(v)} \"${v.text}\" $why (text ${(widest / d).toInt()}x${(textH / d).toInt()}dp, box ${(roomW / d).toInt()}x${(roomH / d).toInt()}dp)"
                    }
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return bad
    }
}
