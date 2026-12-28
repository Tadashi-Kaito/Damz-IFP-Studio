package net.damz.ifpstudio

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Touch-editable 3D mannequin viewport.
 *
 * The mesh is generated locally from shaded ellipsoids/capsules, so the app
 * has a usable 3D reference character without downloading assets. This is
 * not a RenderWare/DFF importer: exact GTA skin weights and DFF hierarchy
 * mapping still require a separate asset-loader implementation.
 */
class SkeletonPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs), GLSurfaceView.Renderer {

    private data class Point3(val x: Float, val y: Float, val z: Float)
    private data class Segment(
        val from: String,
        val to: String,
        val radius: Float,
        val color: FloatArray,
        val bone: String
    )

    private val restJoints = linkedMapOf(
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

    private val skin = floatArrayOf(0.78f, 0.60f, 0.43f, 1f)
    private val shirt = floatArrayOf(0.16f, 0.43f, 0.51f, 1f)
    private val pants = floatArrayOf(0.17f, 0.23f, 0.31f, 1f)
    private val shoe = floatArrayOf(0.075f, 0.09f, 0.12f, 1f)
    private val highlight = floatArrayOf(1f, 0.66f, 0.20f, 1f)

    private val segments = listOf(
        Segment("pelvis", "spine", 0.17f, pants, "Root"),
        Segment("spine", "chest", 0.205f, shirt, "Spine"),
        Segment("chest", "neck", 0.095f, shirt, "Spine"),
        Segment("neck", "head", 0.115f, skin, "Head"),
        Segment("left_shoulder", "left_elbow", 0.085f, shirt, "LeftUpperArm"),
        Segment("left_elbow", "left_wrist", 0.065f, skin, "LeftForeArm"),
        Segment("right_shoulder", "right_elbow", 0.085f, shirt, "RightUpperArm"),
        Segment("right_elbow", "right_wrist", 0.065f, skin, "RightForeArm"),
        Segment("left_hip", "left_knee", 0.105f, pants, "LeftThigh"),
        Segment("left_knee", "left_ankle", 0.078f, pants, "LeftCalf"),
        Segment("left_ankle", "left_toe", 0.083f, shoe, "LeftFoot"),
        Segment("right_hip", "right_knee", 0.105f, pants, "RightThigh"),
        Segment("right_knee", "right_ankle", 0.078f, pants, "RightCalf"),
        Segment("right_ankle", "right_toe", 0.083f, shoe, "RightFoot")
    )

    private val selectedJointMap = mapOf(
        "pelvis" to "Root",
        "spine" to "Spine",
        "chest" to "Spine",
        "neck" to "Head",
        "head" to "Head",
        "left_shoulder" to "LeftUpperArm",
        "left_elbow" to "LeftForeArm",
        "left_wrist" to "LeftForeArm",
        "right_shoulder" to "RightUpperArm",
        "right_elbow" to "RightForeArm",
        "right_wrist" to "RightForeArm",
        "left_hip" to "LeftThigh",
        "left_knee" to "LeftCalf",
        "left_ankle" to "LeftFoot",
        "left_toe" to "LeftFoot",
        "right_hip" to "RightThigh",
        "right_knee" to "RightCalf",
        "right_ankle" to "RightFoot",
        "right_toe" to "RightFoot"
    )

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val projection = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val modelView = FloatArray(16)
    private val mvp = FloatArray(16)
    private var program = 0
    private var positionHandle = 0
    private var normalHandle = 0
    private var mvpHandle = 0
    private var colorHandle = 0
    private lateinit var spherePositions: FloatBuffer
    private lateinit var sphereNormals: FloatBuffer
    private lateinit var sphereIndices: ShortBuffer
    private var indexCount = 0
    private var surfaceWidth = 1
    private var surfaceHeight = 1

    @Volatile private var poseMap: Map<String, FloatArray> = emptyMap()
    @Volatile private var boneTranslationMap: Map<String, FloatArray> = emptyMap()
    @Volatile private var rootTranslation = FloatArray(3)
    @Volatile private var selectedBone = "Root"
    @Volatile private var poseEditMode = false
    @Volatile private var poseTranslateMode = false
    @Volatile var onBoneSelected: ((String) -> Unit)? = null
    @Volatile var onBonePoseChanged: ((String, FloatArray) -> Unit)? = null
    @Volatile var onBoneTranslationChanged: ((String, FloatArray) -> Unit)? = null

    private var yaw = -12f
    private var pitch = 5f
    private var zoom = 1f
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var pinching = false

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoom = (zoom * detector.scaleFactor).coerceIn(0.65f, 2.4f)
                requestRender()
                return true
            }
        })

    init {
        setEGLContextClientVersion(2)
        setRenderer(this)
        renderMode = RENDERMODE_WHEN_DIRTY
        preserveEGLContextOnPause = true
        setBackgroundColor(0xFF141D27.toInt())
    }

    fun setBonePose(
        poses: Map<String, FloatArray>,
        rootPosition: FloatArray = FloatArray(3),
        translations: Map<String, FloatArray> = emptyMap()
    ) {
        poseMap = poses.mapKeys { normalizeBoneName(it.key) }
            .mapValues { (_, value) -> FloatArray(3) { i -> value.getOrElse(i) { 0f } } }
        boneTranslationMap = translations.mapKeys { normalizeBoneName(it.key) }
            .mapValues { (_, value) -> FloatArray(3) { i -> value.getOrElse(i) { 0f } } }
        rootTranslation = FloatArray(3) { i ->
            rootPosition.getOrElse(i) { 0f }.takeIf { it.isFinite() } ?: 0f
        }
        requestRender()
    }

    fun setSelectedBone(name: String) {
        selectedBone = name.ifBlank { "Root" }
        requestRender()
    }

    fun setPoseEditMode(enabled: Boolean) {
        poseEditMode = enabled
    }

    fun setPoseTranslateMode(enabled: Boolean) {
        poseTranslateMode = enabled
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.078f, 0.105f, 0.145f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        normalHandle = GLES20.glGetAttribLocation(program, "aNormal")
        mvpHandle = GLES20.glGetUniformLocation(program, "uMvp")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        createSphereMesh(20, 14)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = max(1, width)
        surfaceHeight = max(1, height)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        Matrix.perspectiveM(projection, 0, 42f, surfaceWidth.toFloat() / surfaceHeight, 0.1f, 100f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (program == 0) return
        GLES20.glUseProgram(program)
        buildViewMatrix(viewMatrix, yaw, pitch, 4.15f / zoom)

        val joints = buildPosedJoints()
        // Torso volume and pelvis give the articulated body a continuous silhouette.
        drawEllipsoid(joints["pelvis"] ?: Point3(0f, 0f, 0f), 0.245f, 0.16f, 0.17f, pants, "Root")
        drawEllipsoid(joints["chest"] ?: Point3(0f, 0.4f, 0f), 0.255f, 0.265f, 0.16f, shirt, "Spine")
        drawEllipsoid(joints["head"] ?: Point3(0f, 0.9f, 0f), 0.145f, 0.185f, 0.135f, skin, "Head")

        segments.forEach { segment ->
            val from = joints[segment.from] ?: return@forEach
            val to = joints[segment.to] ?: return@forEach
            val color = if (normalizeBoneName(segment.bone) == normalizeBoneName(selectedBone)) highlight else segment.color
            drawSegment(from, to, segment.radius, color)
        }

        // Small joint markers make the selectable rig understandable over the mesh.
        joints.forEach { (name, point) ->
            val mapped = selectedJointMap[name] ?: return@forEach
            val c = if (normalizeBoneName(mapped) == normalizeBoneName(selectedBone)) highlight else skin
            drawEllipsoid(point, 0.045f, 0.045f, 0.045f, c, mapped)
        }
    }

    private fun buildViewMatrix(out: FloatArray, yawDegrees: Float, pitchDegrees: Float, distance: Float) {
        Matrix.setLookAtM(out, 0, 0f, 0.03f, distance, 0f, 0.02f, 0f, 0f, 1f, 0f)
        Matrix.rotateM(out, 0, pitchDegrees, 1f, 0f, 0f)
        Matrix.rotateM(out, 0, yawDegrees, 0f, 1f, 0f)
    }

    private fun buildPosedJoints(): Map<String, Point3> {
        val points = restJoints.toMutableMap()
        val currentPoses = poseMap

        fun angles(vararg aliases: String): FloatArray {
            aliases.forEach { alias ->
                currentPoses[normalizeBoneName(alias)]?.let { return it }
            }
            return floatArrayOf(0f, 0f, 0f)
        }

        fun rotate(names: List<String>, pivotName: String, rotation: FloatArray) {
            val pivot = points[pivotName] ?: return
            names.forEach { name ->
                val point = points[name] ?: return@forEach
                points[name] = rotatePointAround(point, pivot, rotation)
            }
        }

        // Root drives the complete mannequin; child tracks are then layered
        // from torso to extremities so the pose remains hierarchically coherent.
        rotate(points.keys.filter { it != "pelvis" }, "pelvis", angles("root", "pelvis", "hips"))
        rotate(
            listOf("chest", "neck", "head", "left_shoulder", "left_elbow", "left_wrist",
                "right_shoulder", "right_elbow", "right_wrist"),
            "spine", angles("spine", "spine1", "torso")
        )
        rotate(listOf("head"), "neck", angles("head"))
        rotate(listOf("left_elbow", "left_wrist"), "left_shoulder",
            angles("leftupperarm", "left_upper_arm", "lupperarm", "leftarm"))
        rotate(listOf("left_wrist"), "left_elbow",
            angles("leftforearm", "left_forearm", "lforearm"))
        rotate(listOf("right_elbow", "right_wrist"), "right_shoulder",
            angles("rightupperarm", "right_upper_arm", "rupperarm", "rightarm"))
        rotate(listOf("right_wrist"), "right_elbow",
            angles("rightforearm", "right_forearm", "rforearm"))
        rotate(listOf("left_knee", "left_ankle", "left_toe"), "left_hip",
            angles("leftthigh", "left_thigh", "lthigh"))
        rotate(listOf("left_ankle", "left_toe"), "left_knee",
            angles("leftcalf", "left_calf", "lcalf"))
        rotate(listOf("left_toe"), "left_ankle", angles("leftfoot", "left_foot", "lfoot"))
        rotate(listOf("right_knee", "right_ankle", "right_toe"), "right_hip",
            angles("rightthigh", "right_thigh", "rthigh"))
        rotate(listOf("right_ankle", "right_toe"), "right_knee",
            angles("rightcalf", "right_calf", "rcalf"))
        rotate(listOf("right_toe"), "right_ankle", angles("rightfoot", "right_foot", "rfoot"))

        // Apply local track translations to the corresponding child chain.
        // GTA IFP stores XYZ values; the viewport maps Y to depth and Z to up.
        fun translate(names: List<String>, track: String) {
            val offset = boneTranslationMap[normalizeBoneName(track)] ?: return
            val dx = (offset.getOrElse(0) { 0f } * 0.12f).coerceIn(-0.75f, 0.75f)
            val dz = (offset.getOrElse(1) { 0f } * 0.12f).coerceIn(-0.75f, 0.75f)
            val dy = (offset.getOrElse(2) { 0f } * 0.12f).coerceIn(-0.75f, 0.75f)
            names.forEach { name ->
                val point = points[name] ?: return@forEach
                points[name] = Point3(point.x + dx, point.y + dy, point.z + dz)
            }
        }
        translate(listOf("chest", "neck", "head", "left_shoulder", "left_elbow", "left_wrist",
            "right_shoulder", "right_elbow", "right_wrist"), "Spine")
        translate(listOf("left_elbow", "left_wrist"), "LeftUpperArm")
        translate(listOf("left_wrist"), "LeftForeArm")
        translate(listOf("right_elbow", "right_wrist"), "RightUpperArm")
        translate(listOf("right_wrist"), "RightForeArm")
        translate(listOf("left_knee", "left_ankle", "left_toe"), "LeftThigh")
        translate(listOf("left_ankle", "left_toe"), "LeftCalf")
        translate(listOf("left_toe"), "LeftFoot")
        translate(listOf("right_knee", "right_ankle", "right_toe"), "RightThigh")
        translate(listOf("right_ankle", "right_toe"), "RightCalf")
        translate(listOf("right_toe"), "RightFoot")

        val ox = (rootTranslation[0] * 0.12f).coerceIn(-1.5f, 1.5f)
        val oz = (rootTranslation[1] * 0.12f).coerceIn(-1.5f, 1.5f)
        val oy = (rootTranslation[2] * 0.12f).coerceIn(-1.5f, 1.5f)
        return points.mapValues { (_, p) -> Point3(p.x + ox, p.y + oy, p.z + oz) }
    }

    private fun rotatePointAround(point: Point3, pivot: Point3, rotation: FloatArray): Point3 {
        val x = (point.x - pivot.x).toDouble()
        val y = (point.y - pivot.y).toDouble()
        val z = (point.z - pivot.z).toDouble()
        val rx = Math.toRadians(rotation.getOrElse(0) { 0f }.toDouble())
        val ry = Math.toRadians(rotation.getOrElse(1) { 0f }.toDouble())
        val rz = Math.toRadians(rotation.getOrElse(2) { 0f }.toDouble())
        val y1 = y * cos(rx) - z * sin(rx)
        val z1 = y * sin(rx) + z * cos(rx)
        val x2 = x * cos(ry) + z1 * sin(ry)
        val z2 = -x * sin(ry) + z1 * cos(ry)
        val x3 = x2 * cos(rz) - y1 * sin(rz)
        val y3 = x2 * sin(rz) + y1 * cos(rz)
        return Point3((pivot.x + x3).toFloat(), (pivot.y + y3).toFloat(), (pivot.z + z2).toFloat())
    }

    private fun drawSegment(from: Point3, to: Point3, radius: Float, color: FloatArray) {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val dz = to.z - from.z
        val length = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
        val mid = Point3((from.x + to.x) * 0.5f, (from.y + to.y) * 0.5f, (from.z + to.z) * 0.5f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, mid.x, mid.y, mid.z)
        val dot = (dy / length).coerceIn(-1f, 1f)
        val angle = Math.toDegrees(acos(dot.toDouble())).toFloat()
        val axisX = dz
        val axisZ = -dx
        val axisLength = sqrt(axisX * axisX + axisZ * axisZ)
        if (axisLength > 0.0001f) {
            Matrix.rotateM(modelMatrix, 0, angle, axisX / axisLength, 0f, axisZ / axisLength)
        }
        Matrix.scaleM(modelMatrix, 0, radius, length * 0.5f + radius * 0.35f, radius)
        drawMesh(color)
    }

    private fun drawEllipsoid(center: Point3, sx: Float, sy: Float, sz: Float, color: FloatArray, bone: String) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, center.x, center.y, center.z)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        val tint = if (normalizeBoneName(bone) == normalizeBoneName(selectedBone)) highlight else color
        drawMesh(tint)
    }

    private fun drawMesh(color: FloatArray) {
        Matrix.multiplyMM(modelView, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, modelView, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)
        GLES20.glUniform4fv(colorHandle, 1, color, 0)
        spherePositions.position(0)
        sphereNormals.position(0)
        sphereIndices.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 0, spherePositions)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, 0, sphereNormals)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, sphereIndices)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(normalHandle)
    }

    private fun createSphereMesh(slices: Int, stacks: Int) {
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        for (stack in 0..stacks) {
            val v = stack.toFloat() / stacks
            val phi = Math.PI * v
            for (slice in 0..slices) {
                val u = slice.toFloat() / slices
                val theta = 2.0 * Math.PI * u
                val x = (sin(phi) * cos(theta)).toFloat()
                val y = cos(phi).toFloat()
                val z = (sin(phi) * sin(theta)).toFloat()
                positions.add(x); positions.add(y); positions.add(z)
                normals.add(x); normals.add(y); normals.add(z)
            }
        }
        val indices = ArrayList<Short>()
        for (stack in 0 until stacks) {
            for (slice in 0 until slices) {
                val first = (stack * (slices + 1) + slice).toShort()
                val second = (first.toInt() + slices + 1).toShort()
                indices.add(first); indices.add((first.toInt() + 1).toShort()); indices.add(second)
                indices.add((first.toInt() + 1).toShort()); indices.add((second.toInt() + 1).toShort()); indices.add(second)
            }
        }
        spherePositions = floatBuffer(positions.toFloatArray())
        sphereNormals = floatBuffer(normals.toFloatArray())
        val indexArray = ShortArray(indices.size) { indices[it] }
        sphereIndices = ByteBuffer.allocateDirect(indexArray.size * 2).order(ByteOrder.nativeOrder())
            .asShortBuffer().apply { put(indexArray); position(0) }
        indexCount = indexArray.size
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
            .asFloatBuffer().apply { put(values); position(0) }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val result = GLES20.glCreateProgram()
        GLES20.glAttachShader(result, vertex)
        GLES20.glAttachShader(result, fragment)
        GLES20.glLinkProgram(result)
        val status = IntArray(1)
        GLES20.glGetProgramiv(result, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(result)
            GLES20.glDeleteProgram(result)
            throw IllegalStateException("3D viewport shader link failed: $log")
        }
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        return result
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("3D viewport shader compile failed: $log")
        }
        return shader
    }

    private fun pickBone(x: Float, y: Float): String? {
        val joints = buildPosedJoints()
        val view = FloatArray(16)
        val projectionMatrix = FloatArray(16)
        val aspect = max(1, width).toFloat() / max(1, height)
        Matrix.perspectiveM(projectionMatrix, 0, 42f, aspect, 0.1f, 100f)
        buildViewMatrix(view, yaw, pitch, 4.15f / zoom)
        var nearest: String? = null
        var bestDistance = 54f * density
        joints.forEach { (jointName, point) ->
            val world = floatArrayOf(point.x, point.y, point.z, 1f)
            val eye = FloatArray(4)
            val clip = FloatArray(4)
            Matrix.multiplyMV(eye, 0, view, 0, world, 0)
            Matrix.multiplyMV(clip, 0, projectionMatrix, 0, eye, 0)
            if (clip[3] <= 0f) return@forEach
            val sx = (clip[0] / clip[3] + 1f) * width * 0.5f
            val sy = (1f - clip[1] / clip[3]) * height * 0.5f
            val distance = kotlin.math.hypot(sx - x, sy - y)
            if (distance < bestDistance) {
                bestDistance = distance
                nearest = selectedJointMap[jointName]
            }
        }
        return nearest
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                downX = event.x
                downY = event.y
                moved = false
                pinching = false
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                pinching = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount > 1 || pinching) return true
                val dx = event.x - lastX
                val dy = event.y - lastY
                if (kotlin.math.hypot(event.x - downX, event.y - downY) > touchSlop) moved = true
                if (moved) {
                    if (poseEditMode && selectedBone.isNotBlank()) {
                        val key = normalizeBoneName(selectedBone)
                        if (poseTranslateMode) {
                            val updated = boneTranslationMap.mapValues { (_, value) -> value.copyOf() }.toMutableMap()
                            val translation = updated[key] ?: floatArrayOf(0f, 0f, 0f)
                            translation[0] = (translation[0] + dx * 0.01f).coerceIn(-20f, 20f)
                            translation[2] = (translation[2] - dy * 0.01f).coerceIn(-20f, 20f)
                            updated[key] = translation
                            boneTranslationMap = updated
                            onBoneTranslationChanged?.invoke(selectedBone, translation.copyOf())
                        } else {
                            val updated = poseMap.mapValues { (_, value) -> value.copyOf() }.toMutableMap()
                            val rotation = updated[key] ?: floatArrayOf(0f, 0f, 0f)
                            rotation[0] = (rotation[0] + dy * 0.65f).coerceIn(-180f, 180f)
                            rotation[2] = (rotation[2] + dx * 0.65f).coerceIn(-180f, 180f)
                            updated[key] = rotation
                            poseMap = updated
                            onBonePoseChanged?.invoke(selectedBone, rotation.copyOf())
                        }
                    } else {
                        yaw += dx / max(1f, width.toFloat()) * 230f
                        pitch = (pitch + dy / max(1f, height.toFloat()) * 170f).coerceIn(-75f, 75f)
                    }
                    requestRender()
                }
                lastX = event.x
                lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved && !pinching) {
                    val picked = pickBone(event.x, event.y)
                    if (picked != null) {
                        selectedBone = picked
                        onBoneSelected?.invoke(picked)
                        requestRender()
                    }
                }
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

    private fun normalizeBoneName(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }

    private fun dp(value: Float): Float = value * density

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform vec4 uColor;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec4 vColor;
            void main() {
                vec3 lightDir = normalize(vec3(-0.35, 0.75, 0.55));
                float diffuse = max(dot(normalize(aNormal), lightDir), 0.0);
                float lighting = 0.38 + diffuse * 0.62;
                vColor = vec4(uColor.rgb * lighting, uColor.a);
                gl_Position = uMvp * vec4(aPosition, 1.0);
            }
        """
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            varying vec4 vColor;
            void main() {
                gl_FragColor = vColor;
            }
        """
    }
}
