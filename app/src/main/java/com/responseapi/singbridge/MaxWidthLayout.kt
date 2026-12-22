package com.responseapi.singbridge

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.min

class MaxWidthLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val parentWidth = MeasureSpec.getSize(widthMeasureSpec)
        val parentHeight = MeasureSpec.getSize(heightMeasureSpec)
        val maxWidth = resources.getDimensionPixelSize(R.dimen.content_max_width)
        val childWidth = min(parentWidth - paddingLeft - paddingRight, maxWidth)
        val childWidthSpec = MeasureSpec.makeMeasureSpec(childWidth.coerceAtLeast(0), MeasureSpec.EXACTLY)
        val childHeightSpec = MeasureSpec.makeMeasureSpec(
            (parentHeight - paddingTop - paddingBottom).coerceAtLeast(0),
            MeasureSpec.EXACTLY,
        )
        for (index in 0 until childCount) {
            getChildAt(index).measure(childWidthSpec, childHeightSpec)
        }
        setMeasuredDimension(parentWidth, parentHeight)
    }
}
