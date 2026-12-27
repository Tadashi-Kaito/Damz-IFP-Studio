package net.damz.ifpstudio

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight perspective-projected reference rig.
 * It is intentionally independent of DFF assets; exact GTA bone mapping
 * and pose deformation are added in a later skeleton-loader stage.
 */
class SkeletonPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private data class Point3(val x: Float, val y: Float, val z: Float)

    private val joints = linkedMapOf(
        "pelvis" to Point3(0f, -0.10f, 0f),
        "spine" to Point3(0f, 0.18f, 0f),
        "chest" to Point3(0f, 0.47f, 0f),
        "neck" to Point3(0f, 0.66f, 0f),
        "head" to Point3(0f, 0.91f, 0f),
        "left_shoulder" to Point3(-0.25f, 0.48f, 0f),
        "left_elbow" to Point3(-0.43f, 0.22f, 0.02f),
        "left_wrist" to Point3(-0.52f, -0.02f, 0.04f),
        "right_shoulder" to Point3(0.25f, 0.48f, 0f),
        "right_elbow" to Point3(0.43f, 0.22f, 0.02f),
        "right_wrist" to Point3(0.52f, -0.02f, 0.04f),
        "left_hip" to Point3(-0.13f, -0.12f, 0f),
        "left_knee" to Point3(-0.16f, -0.48f, 0.01f),
        "left_ankle" to Point3(-0.17f, -0.83f, 0f),
        "left_toe" to Point3(-0.17f, -0.91f, 0.13f),
        "right_hip" to Point3(0.13f, -0.12f, 0f),
        "right_knee" to Point3(0.16f, -0.48f, 0.01f),
        "right_ankle" to Point3(0.17f, -0.83f, 0f),
        "right_toe" to Point3(0.17f, -0.91f, 0.13f)
    )

    private val bones = listOf(
        "pelvis" to "spine",
        "spine" to "chest",
        "chest" to "neck",
        "neck" to "head",
        "left_shoulder" to "chest",
        "chest" to "right_shoulder",
        "left_shoulder" to "left_elbow",
        "left_elbow" to "left_wrist",
        "right_shoulder" to "right_elbow",
        "right_elbow" to "right_wrist",
        "pelvis" to "left_hip",
        "left_hip" to "left_knee",
        "left_knee" to "left_ankle",
        "left_ankle" to "left_toe",
        "pelvis" to "right_hip",
        "right_hip" to "right_knee",
        "right_knee" to "right_ankle",
        "right_ankle" to "right_toe",
        "left_hip" to "right_hip"
    )

    private val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF38D9B5.toInt()
        strokeWidth = dp(4f)
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE9F5F3.toInt()
        style = Paint.Style.FILL
    }
    private val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF31404D.toInt()
        strokeWidth = dp(1f)
        style = Paint.Style.STROKE
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF9AA8B7.toInt()
        textSize = dp(11f)
    }

    private var yaw = -0.35f
    private var pitch = 0.12f
    private var lastX = 0f
    private var lastY = 0f
    private val density = resources.displayMetrics.density

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredHeight = dp(250f).toInt()
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF141D27.toInt())

        val centerX = width / 2f
        val centerY = height * 0.57f
        val scale = minOf(width * 0.66f, height * 0.78f)

        // Floor marker makes camera depth changes easier to read.
        val floor = project(Point3(0f, -0.98f, 0f), centerX, centerY, scale)
        canvas.drawLine(centerX - scale * 0.46f, floor.second, centerX + scale * 0.46f, floor.second, groundPaint)
        canvas.drawCircle(centerX, floor.second, dp(2f), groundPaint)

        val projected = joints.mapValues { (_, p) -> project(p, centerX, centerY, scale) }
        bones.forEach { (from, to) ->
            val a = projected[from] ?: return@forEach
            val b = projected[to] ?: return@forEach
            canvas.drawLine(a.first, a.second, b.first, b.second, bonePaint)
        }

        projected.values.forEach { (x, y) ->
            canvas.drawCircle(x, y, dp(4.1f), jointPaint)
        }

        canvas.drawText("3D REFERENCE RIG", dp(12f), dp(20f), labelPaint)
        canvas.drawText("Drag to rotate • DFF mapping not loaded", dp(12f), height - dp(10f), labelPaint)
    }

    private fun project(point: Point3, centerX: Float, centerY: Float, scale: Float): Pair<Float, Float> {
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cx = cos(pitch)
        val sx = sin(pitch)

        val rotatedX = point.x * cy - point.z * sy
        val depthZ = point.x * sy + point.z * cy
        val rotatedY = point.y * cx - depthZ * sx
        val rotatedZ = point.y * sx + depthZ * cx
        val perspective = 2.8f / (2.8f + rotatedZ)
        return Pair(
            centerX + rotatedX * scale * perspective,
            centerY - rotatedY * scale * perspective
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                yaw += dx / maxOf(1f, width.toFloat()) * 3.2f
                pitch = (pitch + dy / maxOf(1f, height.toFloat()) * 2.1f).coerceIn(-0.85f, 0.85f)
                lastX = event.x
                lastY = event.y
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun dp(value: Float): Float = value * density
}
