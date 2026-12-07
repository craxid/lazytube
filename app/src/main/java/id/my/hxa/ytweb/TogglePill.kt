package id.my.hxa.ytweb

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

// Saklar gambar sendiri: rel 46x28dp + bulatan putih, digambar
// langsung di onDraw. Widget Switch bawaan dirender berantakan di
// beberapa kulit OEM (rel melebar, bulatan meluber, terlihat di HP
// user dgn v1.4.0), jadi bentuknya dikunci di sini biar sama persis
// di semua perangkat.
class TogglePill @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var isChecked: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private var listener: ((Boolean) -> Unit)? = null

    fun setOnCheckedChangeListener(l: (Boolean) -> Unit) {
        listener = l
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        setMeasuredDimension((46 * d).toInt(), (28 * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        // rel
        paint.color = if (isChecked) 0xFF3EA6FF.toInt() else 0xFF4D4D4D.toInt()
        canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, paint)
        // bulatan: nempel kanan pas nyala, kiri pas mati
        paint.color = 0xFFFFFFFF.toInt()
        val r = 10 * d
        val cx = if (isChecked) w - 14 * d else 14 * d
        canvas.drawCircle(cx, h / 2, r, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        if (event.action == MotionEvent.ACTION_UP) {
            isChecked = !isChecked
            performClick()
            listener?.invoke(isChecked)
            return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
