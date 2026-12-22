package com.responseapi.singbridge

import android.content.Context
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import java.util.WeakHashMap

object SpringPress {

    private const val PRESSED_SCALE = 0.97f
    private const val DAMPING_RATIO = 1f
    private const val STIFFNESS = 400f

    private val animations = WeakHashMap<View, Pair<SpringAnimation, SpringAnimation>>()

    fun attach(view: View) {
        view.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> animateTo(target, PRESSED_SCALE)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animateTo(target, 1f)
            }
            false
        }
    }

    private fun animateTo(view: View, target: Float) {
        if (reducedMotion(view.context)) {
            view.scaleX = target
            view.scaleY = target
            return
        }
        animations[view]?.let { (x, y) ->
            x.cancel()
            y.cancel()
        }
        val force = SpringForce(target).setDampingRatio(DAMPING_RATIO).setStiffness(STIFFNESS)
        val scaleX = SpringAnimation(view, DynamicAnimation.SCALE_X, target).setSpring(force)
        val scaleY = SpringAnimation(view, DynamicAnimation.SCALE_Y, target).setSpring(force)
        animations[view] = scaleX to scaleY
        scaleX.start()
        scaleY.start()
    }

    private fun reducedMotion(context: Context): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}
