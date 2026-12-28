package net.damz.ifpstudio

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import java.io.ByteArrayOutputStream

private data class AnimationDraft(
    val name: String,
    val fps: Int,
    val frameCount: Int,
    val keyframes: MutableList<DraftKeyframe> = mutableListOf(),
    val translationBones: MutableSet<String> = mutableSetOf()
)

class MainActivity : Activity() {
    private lateinit var page: LinearLayout
    private var loadedBytes: ByteArray? = null
    private var loadedName: String = ""
    private var loadedReport: IfpReport? = null
    private var draft: AnimationDraft? = null
    private var showSceneEditor: Boolean = false
    private val draftHistory = DraftHistory(maxEntries = 25)
    private var pendingProjectJson: String? = null
    private var pendingIfpBytes: ByteArray? = null
    private var editingKeyframe: DraftKeyframe? = null
    private var visibleKeyframeCount: Int = KEYFRAME_PAGE_SIZE
    private var keyframeSearchQuery: String = ""
    private var selectedTimelineFrame: Int = 0
    private var skeletonPreview: SkeletonPreviewView? = null
    private var selectedPreviewBone: String = "Root"
    private var previewPoseSampler: AnimationPoseSampler? = null
    private var previewPlaybackAnimator: ValueAnimator? = null
    private var previewPlaybackButton: Button? = null
    private var previewTimeline: SeekBar? = null
    private var previewFrameReadout: TextView? = null
    private var previewFrameInput: EditText? = null

    companion object {
        private const val REQUEST_OPEN_IFP = 1001
        private const val REQUEST_EXPORT_IFP = 1002
        private const val REQUEST_SAVE_PROJECT = 1003
        private const val REQUEST_EXPORT_DRAFT = 1004
        private const val REQUEST_OPEN_PROJECT = 1005
        private const val MAX_FILE_BYTES = 128 * 1024 * 1024
        private const val MAX_DRAFT_KEYFRAMES = 20000
        private const val KEYFRAME_PAGE_SIZE = 100
        private const val BG = 0xFF10151D.toInt()
        private const val PANEL = 0xFF1A222D.toInt()
        private const val TEXT = 0xFFF2F5F8.toInt()
        private const val MUTED = 0xFF9AA8B7.toInt()
        private const val ACCENT = 0xFF38D9B5.toInt()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        render()
    }

    private fun render() {
        stopPreviewPlayback()
        skeletonPreview = null
        previewPoseSampler = null
        previewPlaybackButton = null
        previewTimeline = null
        previewFrameReadout = null
        previewFrameInput = null
        val scroll = ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
        }
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
            setBackgroundColor(BG)
        }
        scroll.addView(page)
        setContentView(scroll)

        if (showSceneEditor && draft != null) {
            page.setPadding(dp(8), dp(8), dp(8), dp(18))
            val toolbar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            toolbar.addView(
                text("SCENE EDITOR", 17, ACCENT, true),
                LinearLayout.LayoutParams(0, dp(48), 1f)
            )
            toolbar.addView(
                actionButton("WORKSHOP", 0xFF2A3948.toInt()) {
                    showSceneEditor = false
                    render()
                },
                LinearLayout.LayoutParams(dp(112), dp(44))
            )
            page.addView(toolbar, lp(bottom = 5))
            page.addView(
                text("${draft!!.name}  •  ${draft!!.frameCount} frames  •  ${draft!!.fps} FPS", 12, MUTED),
                lp(bottom = 8)
            )
            renderDraft(draft!!)
            return
        }

        page.addView(text("DAMZ / MODDING TOOLS", 12, ACCENT, true), lp(bottom = 5))
        page.addView(text("IFP STUDIO", 29, TEXT, true), lp(bottom = 2))
        page.addView(text("Android • GTA San Andreas • v0.3.0-alpha04", 13, MUTED), lp(bottom = 18))

        val intro = panel()
        intro.addView(text("Animation workshop", 18, TEXT, true), lp(bottom = 7))
        intro.addView(text(
            "Import file IFP, inspect struktur ANP3, atau buat draft animasi berbasis bone dan keyframe. Semua proses file dilakukan lokal di perangkat.",
            14, MUTED
        ), lp())
        page.addView(intro, lp(bottom = 14))

        page.addView(actionButton("IMPORT FILE IFP", ACCENT) { openIfpPicker() }, lp(bottom = 8))
        page.addView(actionButton("BUKA PROJECT (.JSON)", 0xFF2A3948.toInt()) { openProjectPicker() }, lp(bottom = 8))
        page.addView(actionButton("BUAT PROJECT ANIMASI", 0xFF2A3948.toInt()) { showNewProjectDialog() }, lp(bottom = 8))

        if (loadedReport != null) renderImportedFile(loadedReport!!)
        if (draft != null) {
            page.addView(actionButton("LANJUTKAN EDIT SCENE: ${draft!!.name}", ACCENT) {
                showSceneEditor = true
                render()
            }, lp(top = 14))
        }

        page.addView(text(
            "Catatan alpha: file IFP sumber dapat disalin tanpa perubahan. Draft dapat diekspor sebagai ANP3 terkompresi dengan rotasi dan translasi per-track; uji di GTA SA Android tetap wajib.",
            11, MUTED
        ), lp(top = 18))
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (showSceneEditor) {
            showSceneEditor = false
            render()
        } else {
            super.onBackPressed()
        }
    }

    private fun renderImportedFile(report: IfpReport) {
        val card = panel()
        card.addView(text("IFP INSPECTOR", 11, ACCENT, true), lp(bottom = 8))
        card.addView(text(loadedName.ifBlank { "animation.ifp" }, 17, TEXT, true), lp(bottom = 4))
        card.addView(text("${formatBytes(report.fileSize)}  •  ${report.format}", 13, MUTED), lp(bottom = 8))

        if (report.internalName.isNotBlank()) {
            card.addView(text("Animation block: ${report.internalName}", 13, TEXT), lp(bottom = 4))
        }
        card.addView(text(
            "${report.animations.size} animasi  •  ${report.totalBoneTracks} bone tracks  •  ${report.totalKeyframes} keyframes",
            13, TEXT, true
        ), lp(bottom = 10))

        if (report.animations.isEmpty()) {
            card.addView(text(
                "Belum ada daftar animasi yang dapat ditampilkan. Untuk saat ini parser membaca ANP3; format ANPK legacy belum didukung.",
                12, MUTED
            ), lp(bottom = 8))
        } else {
            report.animations.take(60).forEachIndexed { animationIndex, animation ->
                val section = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(11), dp(10), dp(11), dp(10))
                    background = rounded(0xFF222D39.toInt(), 12)
                }
                section.addView(text(
                    "${animationIndex + 1}.  ${animation.name}",
                    14, TEXT, true
                ), lp(bottom = 4))
                section.addView(text(
                    "${animation.boneTracks.size} bone tracks  •  ${animation.actualFrameDataSize} B frame data  •  flags ${animation.flags}",
                    11, MUTED
                ), lp(bottom = 7))

                animation.boneTracks.take(32).forEach { bone ->
                    val translationLabel = if (bone.hasTranslation) "rotation + translation" else "rotation only"
                    section.addView(text(
                        "• ${bone.name}  [ID ${bone.boneId}]",
                        12, TEXT, true
                    ), lp(bottom = 1))
                    section.addView(text(
                        "  ${bone.frameCount} frames  •  ${bone.frameTypeName}  •  ${if (bone.isCompressed) "compressed" else "uncompressed"}  •  $translationLabel",
                        10, MUTED
                    ), lp(bottom = 2))

                    val sample = bone.keyframes.firstOrNull()
                    if (sample != null) {
                        section.addView(text(
                            "  first frame: t=${String.format("%.3f", sample.cumulativeTimeSeconds)}s  q=(${String.format("%.3f", sample.rotationX)}, ${String.format("%.3f", sample.rotationY)}, ${String.format("%.3f", sample.rotationZ)}, ${String.format("%.3f", sample.rotationW)})" +
                                if (bone.hasTranslation) "  p=(${String.format("%.3f", sample.positionX)}, ${String.format("%.3f", sample.positionY)}, ${String.format("%.3f", sample.positionZ)})" else "",
                            10, MUTED
                        ), lp(bottom = 5))
                    }
                }
                if (animation.boneTracks.size > 32) {
                    section.addView(text("+ ${animation.boneTracks.size - 32} bone tracks lainnya", 10, MUTED), lp(top = 3))
                }
                section.addView(actionButton("BUAT DRAFT DARI ANIMASI INI", 0xFF2A3948.toInt()) {
                    makeDraftFromImportedAnimation(animation)
                }, lp(top = 8))
                card.addView(section, lp(bottom = 9))
            }
            if (report.animations.size > 60) {
                card.addView(text("+ ${report.animations.size - 60} animasi lainnya", 11, MUTED), lp(bottom = 8))
            }
        }

        if (!report.warning.isNullOrBlank()) {
            card.addView(text(report.warning, 11, 0xFFFFC978.toInt()), lp(top = 8))
        }
        card.addView(actionButton("EXPORT SALINAN IFP ASLI", 0xFF2A3948.toInt()) { exportOriginal() }, lp(top = 12))
        page.addView(card, lp(top = 14))
    }

    private fun renderDraft(current: AnimationDraft) {
        previewPoseSampler = AnimationPoseSampler(current.keyframes)
        val card = panel()
        card.addView(text("ANIMATION DRAFT", 11, ACCENT, true), lp(bottom = 7))
        card.addView(text(current.name, 19, TEXT, true), lp(bottom = 3))
        card.addView(text("${current.frameCount} frames  •  ${current.fps} FPS  •  ${current.frameCount.toFloat() / current.fps} detik", 12, MUTED), lp(bottom = 14))

        card.addView(text("3D SKELETON PREVIEW", 11, ACCENT, true), lp(bottom = 7))
        val preview = SkeletonPreviewView(this)
        skeletonPreview = preview
        preview.setSelectedBone(selectedPreviewBone)
        updateSkeletonPreview(current, selectedTimelineFrame)
        card.addView(
            preview,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(430)).apply {
                bottomMargin = dp(14)
            }
        )
        var poseEditMode = false
        card.addView(actionButton("MODE KAMERA / EDIT BONE", 0xFF2A3948.toInt()) {
            poseEditMode = !poseEditMode
            preview.setPoseEditMode(poseEditMode)
            toast(if (poseEditMode) "Mode edit bone aktif: drag model untuk memutar bone terpilih." else "Mode kamera aktif: drag untuk memutar kamera.")
        }, lp(bottom = 8))
        card.addView(text("Mannequin humanoid 3D bawaan. Ketuk bagian tubuh untuk memilih bone, cubit untuk zoom, dan aktifkan Mode Edit Bone untuk mengubah rotasi dengan drag.", 11, MUTED), lp(bottom = 14))

        var selectedPose = editingKeyframe?.takeIf { current.keyframes.contains(it) }
        if (selectedPose != null) {
            selectedPreviewBone = selectedPose.bone
            preview.setSelectedBone(selectedPreviewBone)
        }
        card.addView(text(
            if (selectedPose == null) "Tambah keyframe rotasi bone" else "Edit keyframe terpilih",
            14, TEXT, true
        ), lp(bottom = 4))
        card.addView(text("Gunakan nama bone/frame yang sama persis dengan skeleton DFF yang dipakai GTA SA.", 11, MUTED), lp(bottom = 8))
        val boneNameInput = editField(
            "Nama bone (maks. 24 karakter ASCII)",
            selectedPose?.bone ?: selectedPreviewBone,
            InputType.TYPE_CLASS_TEXT
        )
        card.addView(boneNameInput, lp(bottom = 8))

        val frameInput = editField(
            "Frame (0-${current.frameCount - 1})",
            (selectedPose?.frame ?: selectedTimelineFrame.coerceIn(0, current.frameCount - 1)).toString(),
            InputType.TYPE_CLASS_NUMBER
        )
        previewFrameInput = frameInput
        val frameInputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        frameInputRow.addView(
            frameInput,
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(7) }
        )
        frameInputRow.addView(actionButton("GO", ACCENT) {
            val requestedFrame = parseTimelineFrameInput(
                frameInput.text.toString(),
                current.frameCount
            )
            if (requestedFrame == null) {
                toast("Masukkan nomor frame 0-" + (current.frameCount - 1) + ".")
            } else {
                selectTimelineFrame(current, requestedFrame)
            }
        }, LinearLayout.LayoutParams(dp(76), dp(48)))
        card.addView(frameInputRow, lp(bottom = 5))
        val frameReadout = text(
            "TIMELINE  •  FRAME ${frameInput.text} / ${current.frameCount - 1}",
            11, ACCENT, true
        )
        card.addView(frameReadout, lp(bottom = 3))
        val timeline = SeekBar(this).apply {
            max = (current.frameCount - 1).coerceAtLeast(0)
            progress = frameInput.text.toString().toIntOrNull()?.coerceIn(0, max) ?: 0
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    selectedTimelineFrame = progress
                    frameReadout.text = "TIMELINE  •  FRAME $progress / ${current.frameCount - 1}"
                    if (fromUser) {
                        updateSkeletonPreview(current, progress)
                        frameInput.setText(progress.toString())
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    stopPreviewPlayback()
                }
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        previewTimeline = timeline
        previewFrameReadout = frameReadout
        card.addView(timeline, lp(bottom = 6))

        val navigationRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun navigationButton(label: String, onClick: () -> Unit) {
            val button = actionButton(label, 0xFF2A3948.toInt(), onClick)
            navigationRow.addView(
                button,
                LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    if (navigationRow.childCount > 0) leftMargin = dp(4)
                }
            )
        }
        navigationButton("−1") {
            selectTimelineFrame(current, selectedTimelineFrame - 1)
        }
        navigationButton("KEY ◀") {
            val frame = findAdjacentKeyframeFrame(
                current.keyframes.map { it.frame },
                selectedTimelineFrame,
                direction = -1,
                frameCount = current.frameCount
            )
            if (frame != null) selectTimelineFrame(current, frame)
            else toast("Tidak ada keyframe sebelumnya.")
        }
        navigationButton("KEY ▶") {
            val frame = findAdjacentKeyframeFrame(
                current.keyframes.map { it.frame },
                selectedTimelineFrame,
                direction = 1,
                frameCount = current.frameCount
            )
            if (frame != null) selectTimelineFrame(current, frame)
            else toast("Tidak ada keyframe berikutnya.")
        }
        navigationButton("+1") {
            selectTimelineFrame(current, selectedTimelineFrame + 1)
        }
        card.addView(navigationRow, lp(bottom = 8))
        card.addView(actionButton("HAPUS SEMUA KEYFRAME DI FRAME INI", 0xFF54323A.toInt()) {
            val frameToClear = selectedTimelineFrame.coerceIn(0, current.frameCount - 1)
            val keysAtFrame = current.keyframes.filter { it.frame == frameToClear }
            if (keysAtFrame.isEmpty()) {
                toast("Tidak ada keyframe pada frame $frameToClear.")
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Hapus pose frame $frameToClear?")
                    .setMessage("Sebanyak ${keysAtFrame.size} keyframe dari semua bone pada frame ini akan dihapus. Aksi dapat dibatalkan dengan Undo.")
                    .setNegativeButton("BATAL", null)
                    .setPositiveButton("HAPUS") { _, _ ->
                        draftHistory.record(current.keyframes, current.translationBones)
                        current.keyframes.removeAll { it.frame == frameToClear }
                        current.translationBones.removeAll { bone ->
                            current.keyframes.none { it.bone == bone }
                        }
                        if (editingKeyframe?.frame == frameToClear) editingKeyframe = null
                        render()
                        toast("${keysAtFrame.size} keyframe dihapus dari frame $frameToClear.")
                    }
                    .show()
            }
        }, lp(bottom = 8))

        card.addView(actionButton("PINDAHKAN SELURUH POSE KE FRAME", 0xFF3B4654.toInt()) {
            val sourceFrame = selectedTimelineFrame.coerceIn(0, current.frameCount - 1)
            val targetFrame = parseTimelineFrameInput(
                frameInput.text.toString(),
                current.frameCount
            )
            if (targetFrame == null) {
                toast("Masukkan nomor frame tujuan 0-${current.frameCount - 1}.")
            } else {
                val movedPose = try {
                    movePoseToFrame(
                        current.keyframes,
                        sourceFrame,
                        targetFrame,
                        current.frameCount
                    )
                } catch (error: IllegalArgumentException) {
                    toast(error.message ?: "Pose tidak dapat dipindahkan.")
                    null
                }
                if (movedPose != null) {
                    AlertDialog.Builder(this)
                        .setTitle("Pindahkan pose frame $sourceFrame?")
                        .setMessage(
                            "Sebanyak ${movedPose.size} keyframe dari semua bone akan dipindahkan ke frame $targetFrame. " +
                                "Frame sumber menjadi kosong. Aksi dapat dibatalkan dengan Undo."
                        )
                        .setNegativeButton("BATAL", null)
                        .setPositiveButton("PINDAHKAN") { _, _ ->
                            draftHistory.record(current.keyframes, current.translationBones)
                            current.keyframes.removeAll { it.frame == sourceFrame }
                            current.keyframes.addAll(movedPose)
                            current.keyframes.sortWith(
                                compareBy<DraftKeyframe> { it.bone }.thenBy { it.frame }
                            )
                            selectedTimelineFrame = targetFrame
                            editingKeyframe = null
                            render()
                            toast("${movedPose.size} keyframe dipindahkan ke frame $targetFrame.")
                        }
                        .show()
                }
            }
        }, lp(bottom = 8))

        previewPlaybackButton = actionButton("▶ Putar preview", 0xFF2A3948.toInt()) {
            togglePreviewPlayback(current)
        }
        card.addView(previewPlaybackButton, lp(bottom = 10))

        val rotationRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val decimalInput = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED or InputType.TYPE_NUMBER_FLAG_DECIMAL
        val rx = editField("Rot X°", selectedPose?.rx?.toString() ?: "0", decimalInput)
        val ry = editField("Rot Y°", selectedPose?.ry?.toString() ?: "0", decimalInput)
        val rz = editField("Rot Z°", selectedPose?.rz?.toString() ?: "0", decimalInput)
        rotationRow.addView(rx, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        rotationRow.addView(ry, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        rotationRow.addView(rz, LinearLayout.LayoutParams(0, dp(48), 1f))
        card.addView(rotationRow, lp(bottom = 5))
        card.addView(actionButton("SALIN ROTASI DARI PREVIEW", 0xFF2A3948.toInt()) {
            val boneName = boneNameInput.text.toString().trim()
            val targetFrame = parseTimelineFrameInput(
                frameInput.text.toString(),
                current.frameCount
            ) ?: selectedTimelineFrame
            val sampled = (previewPoseSampler ?: AnimationPoseSampler(current.keyframes))
                .sample(targetFrame)
            val rotation = findSampledBoneRotation(sampled.rotations, boneName)
            if (rotation == null) {
                toast("Belum ada rotasi preview untuk bone '$boneName'.")
            } else {
                rx.setText(rotation[0].toString())
                ry.setText(rotation[1].toString())
                rz.setText(rotation[2].toString())
                toast("Rotasi interpolasi frame $targetFrame disalin.")
            }
        }, lp(bottom = 10))

        val translationCheck = CheckBox(this).apply {
            text = "Simpan translasi untuk track ini (ANP3 frame type 4)"
            textSize = 12f
            setTextColor(MUTED)
            isChecked = current.translationBones.contains(selectedPose?.bone ?: boneNameInput.text.toString())
        }
        card.addView(translationCheck, lp(bottom = 4))
        val positionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val px = editField("Pos X", selectedPose?.px?.toString() ?: "0", decimalInput)
        val py = editField("Pos Y", selectedPose?.py?.toString() ?: "0", decimalInput)
        val pz = editField("Pos Z", selectedPose?.pz?.toString() ?: "0", decimalInput)
        positionRow.addView(px, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        positionRow.addView(py, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        positionRow.addView(pz, LinearLayout.LayoutParams(0, dp(48), 1f))
        card.addView(positionRow, lp(bottom = 10))

        preview.onBoneSelected = { picked ->
            selectedPreviewBone = picked
            preview.setSelectedBone(picked)
            boneNameInput.setText(picked)
            val existing = current.keyframes.firstOrNull {
                it.bone.equals(picked, ignoreCase = true) && it.frame == selectedTimelineFrame
            }
            selectedPose = existing
            editingKeyframe = existing
            if (existing != null) {
                rx.setText(existing.rx.toString())
                ry.setText(existing.ry.toString())
                rz.setText(existing.rz.toString())
                px.setText(existing.px.toString())
                py.setText(existing.py.toString())
                pz.setText(existing.pz.toString())
                translationCheck.isChecked = current.translationBones.contains(picked)
                toast("Bone $picked dipilih; keyframe frame $selectedTimelineFrame dimuat.")
            } else {
                rx.setText("0")
                ry.setText("0")
                rz.setText("0")
                px.setText("0")
                py.setText("0")
                pz.setText("0")
                translationCheck.isChecked = current.translationBones.contains(picked)
                toast("Bone $picked dipilih.")
            }
        }
        preview.onBonePoseChanged = { _, rotation ->
            rx.setText(rotation.getOrElse(0) { 0f }.toString())
            ry.setText(rotation.getOrElse(1) { 0f }.toString())
            rz.setText(rotation.getOrElse(2) { 0f }.toString())
        }

        card.addView(actionButton(if (selectedPose == null) "TAMBAH KEYFRAME" else "UPDATE KEYFRAME", ACCENT) {
            val frame = frameInput.text.toString().toIntOrNull()
            val x = rx.text.toString().toFloatOrNull()
            val y = ry.text.toString().toFloatOrNull()
            val z = rz.text.toString().toFloatOrNull()
            val posX = px.text.toString().toFloatOrNull()
            val posY = py.text.toString().toFloatOrNull()
            val posZ = pz.text.toString().toFloatOrNull()
            val boneName = boneNameInput.text.toString().trim()
            val validBoneName = boneName.isNotEmpty() && boneName.length <= 24 && boneName.all { it.code in 32..126 }
            if (!validBoneName) {
                toast("Nama bone harus 1-24 karakter ASCII.")
            } else if (frame == null || frame !in 0 until current.frameCount ||
                x == null || y == null || z == null || posX == null || posY == null || posZ == null ||
                !x.isFinite() || !y.isFinite() || !z.isFinite() ||
                !posX.isFinite() || !posY.isFinite() || !posZ.isFinite()
            ) {
                toast("Periksa frame, rotasi, dan posisi. Nilai harus berupa angka terbatas.")
            } else if (hasKeyframeCollision(current.keyframes, boneName, frame, selectedPose)) {
                toast("Bone '$boneName' sudah memiliki keyframe pada frame $frame. Pilih keyframe tersebut untuk mengeditnya.")
            } else if (current.keyframes.size >= MAX_DRAFT_KEYFRAMES &&
                current.keyframes.none { it.bone == boneName && it.frame == frame } &&
                selectedPose == null
            ) {
                toast("Batas project adalah $MAX_DRAFT_KEYFRAMES keyframe.")
            } else {
                // Save the previous editable state so this add/update can be undone.
                draftHistory.record(current.keyframes, current.translationBones)
                // One pose per bone per frame: update the selected pose or upsert by name/frame.
                selectedPose?.let { oldPose ->
                    current.keyframes.removeAll { it.bone == oldPose.bone && it.frame == oldPose.frame }
                }
                current.keyframes.removeAll { it.bone == boneName && it.frame == frame }
                current.keyframes += DraftKeyframe(boneName, frame, x, y, z, posX, posY, posZ)
                val previousSelectedPose = selectedPose
                if (previousSelectedPose != null && previousSelectedPose.bone != boneName &&
                    current.keyframes.none { it.bone == previousSelectedPose.bone }
                ) {
                    current.translationBones.remove(previousSelectedPose.bone)
                }
                if (translationCheck.isChecked) current.translationBones.add(boneName)
                else current.translationBones.remove(boneName)
                current.keyframes.sortWith(compareBy<DraftKeyframe> { it.bone }.thenBy { it.frame })
                editingKeyframe = null
                selectedTimelineFrame = frame
                render()
                toast("Pose keyframe disimpan.")
            }
        }, lp(bottom = 7))
        val selectedPoseForDuplication = selectedPose
        if (selectedPoseForDuplication != null) {
            card.addView(actionButton("DUPLIKASI KEYFRAME KE FRAME", 0xFF2A3948.toInt()) {
                val targetFrame = parseTimelineFrameInput(
                    frameInput.text.toString(),
                    current.frameCount
                )
                if (targetFrame == null) {
                    toast("Masukkan nomor frame 0-${current.frameCount - 1}.")
                } else {
                    try {
                        val duplicated = duplicateKeyframeToFrame(
                            current.keyframes,
                            selectedPoseForDuplication,
                            targetFrame,
                            current.frameCount
                        )
                        draftHistory.record(current.keyframes, current.translationBones)
                        current.keyframes += duplicated
                        current.keyframes.sortWith(
                            compareBy<DraftKeyframe> { it.bone }.thenBy { it.frame }
                        )
                        selectedTimelineFrame = targetFrame
                        editingKeyframe = duplicated
                        render()
                        toast("Keyframe disalin ke frame $targetFrame.")
                    } catch (error: IllegalArgumentException) {
                        toast(error.message ?: "Keyframe tidak dapat diduplikasi.")
                    }
                }
            }, lp(bottom = 7))
            card.addView(actionButton("DUPLIKASI SELURUH POSE KE FRAME", 0xFF2A3948.toInt()) {
                val targetFrame = parseTimelineFrameInput(
                    frameInput.text.toString(),
                    current.frameCount
                )
                if (targetFrame == null) {
                    toast("Masukkan nomor frame 0-${current.frameCount - 1}.")
                } else {
                    try {
                        val duplicatedPose = duplicatePoseToFrame(
                            current.keyframes,
                            selectedPoseForDuplication.frame,
                            targetFrame,
                            current.frameCount
                        )
                        if (current.keyframes.size + duplicatedPose.size > MAX_DRAFT_KEYFRAMES) {
                            throw IllegalArgumentException("Batas project adalah $MAX_DRAFT_KEYFRAMES keyframe.")
                        }
                        draftHistory.record(current.keyframes, current.translationBones)
                        current.keyframes.addAll(duplicatedPose)
                        current.keyframes.sortWith(
                            compareBy<DraftKeyframe> { it.bone }.thenBy { it.frame }
                        )
                        selectedTimelineFrame = targetFrame
                        editingKeyframe = duplicatedPose.firstOrNull {
                            it.bone == selectedPoseForDuplication.bone
                        }
                        render()
                        toast("${duplicatedPose.size} keyframe pose disalin ke frame $targetFrame.")
                    } catch (error: IllegalArgumentException) {
                        toast(error.message ?: "Pose tidak dapat diduplikasi.")
                    }
                }
            }, lp(bottom = 7))
            card.addView(actionButton("BATAL EDIT", 0xFF2A3948.toInt()) {
                editingKeyframe = null
                render()
            }, lp(bottom = 12))
        }

        card.addView(text("CARI KEYFRAME", 11, ACCENT, true), lp(bottom = 5))
        val keyframeSearchInput = editField(
            "Nama bone atau frame (mis. Root / 12)",
            keyframeSearchQuery,
            InputType.TYPE_CLASS_TEXT
        )
        val keyframeSearchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        keyframeSearchRow.addView(
            keyframeSearchInput,
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) }
        )
        keyframeSearchRow.addView(
            actionButton("FILTER", ACCENT) {
                keyframeSearchQuery = keyframeSearchInput.text.toString().trim()
                visibleKeyframeCount = KEYFRAME_PAGE_SIZE
                render()
            },
            LinearLayout.LayoutParams(dp(82), dp(48)).apply { rightMargin = dp(5) }
        )
        keyframeSearchRow.addView(
            actionButton("RESET", 0xFF2A3948.toInt()) {
                keyframeSearchQuery = ""
                visibleKeyframeCount = KEYFRAME_PAGE_SIZE
                render()
            },
            LinearLayout.LayoutParams(dp(76), dp(48))
        )
        card.addView(keyframeSearchRow, lp(bottom = 8))

        val historyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val undoButton = actionButton("↶ UNDO", 0xFF2A3948.toInt()) {
            val restored = draftHistory.undo(current.keyframes, current.translationBones)
            if (restored == null) {
                toast("Tidak ada perubahan untuk dibatalkan.")
            } else {
                restoreDraftSnapshot(current, restored)
                toast("Perubahan dibatalkan.")
            }
        }
        undoButton.isEnabled = draftHistory.canUndo
        historyRow.addView(
            undoButton,
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) }
        )
        val redoButton = actionButton("↷ REDO", 0xFF2A3948.toInt()) {
            val restored = draftHistory.redo(current.keyframes, current.translationBones)
            if (restored == null) {
                toast("Tidak ada perubahan untuk diulang.")
            } else {
                restoreDraftSnapshot(current, restored)
                toast("Perubahan diulang.")
            }
        }
        redoButton.isEnabled = draftHistory.canRedo
        historyRow.addView(
            redoButton,
            LinearLayout.LayoutParams(0, dp(44), 1f)
        )
        card.addView(historyRow, lp(bottom = 12))

        val matchingKeyframes = filterKeyframes(current.keyframes, keyframeSearchQuery)
        val keyframeCountLabel = if (keyframeSearchQuery.isBlank()) {
            "${matchingKeyframes.size}"
        } else {
            "${matchingKeyframes.size} / ${current.keyframes.size}"
        }
        card.addView(text("KEYFRAMES  •  $keyframeCountLabel", 13, TEXT, true), lp(bottom = 6))
        if (current.keyframes.isEmpty()) {
            card.addView(text("Belum ada keyframe. Pilih bone dan tambahkan pose pertama.", 12, MUTED), lp(bottom = 8))
        } else if (matchingKeyframes.isEmpty()) {
            card.addView(text("Tidak ada keyframe yang cocok dengan filter '${keyframeSearchQuery}'.", 12, MUTED), lp(bottom = 8))
        } else {
            val visibleKeyframes = matchingKeyframes.take(visibleKeyframeCount)
            visibleKeyframes.forEach { key ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val details = text(
                    "F${key.frame}  ${key.bone}\nR: ${key.rx}, ${key.ry}, ${key.rz}" +
                        if (current.translationBones.contains(key.bone)) "\nP: ${key.px}, ${key.py}, ${key.pz}" else "",
                    12, TEXT
                )
                row.addView(details, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val edit = actionButton("EDIT", 0xFF2A3948.toInt()) {
                    editingKeyframe = key
                    selectedTimelineFrame = key.frame
                    render()
                }
                row.addView(edit, LinearLayout.LayoutParams(dp(70), dp(42)).apply { rightMargin = dp(5) })
                val remove = actionButton("HAPUS", 0xFF54323A.toInt()) {
                    draftHistory.record(current.keyframes, current.translationBones)
                    current.keyframes.remove(key)
                    if (current.keyframes.none { it.bone == key.bone }) {
                        current.translationBones.remove(key.bone)
                    }
                    if (editingKeyframe == key) editingKeyframe = null
                    render()
                }
                row.addView(remove, LinearLayout.LayoutParams(dp(75), dp(42)))
                card.addView(row, lp(bottom = 7))
            }
            if (visibleKeyframes.size < matchingKeyframes.size) {
                card.addView(text(
                    "Menampilkan ${visibleKeyframes.size} dari ${matchingKeyframes.size} hasil filter.",
                    11, MUTED
                ), lp(top = 3, bottom = 5))
                card.addView(actionButton("TAMPILKAN 100 LAGI", 0xFF2A3948.toInt()) {
                    visibleKeyframeCount = nextKeyframeVisibleCount(
                        visibleKeyframeCount,
                        matchingKeyframes.size,
                        KEYFRAME_PAGE_SIZE
                    )
                    render()
                }, lp(bottom = 8))
            }
        }

        card.addView(text(
            "Export ANP3 memakai quaternion terkompresi; track yang dicentang menyimpan posisi sebagai translasi. Mannequin 3D bawaan adalah rig referensi untuk menyusun pose, bukan skin DFF asli.",
            11, MUTED
        ), lp(top = 10, bottom = 10))
        card.addView(actionButton("SIMPAN PROJECT (.JSON)", 0xFF2A3948.toInt()) { saveDraft() }, lp(bottom = 7))
        card.addView(actionButton("EXPORT ANP3 IFP (EKSPERIMENTAL)", ACCENT) { exportDraftIfp() }, lp(bottom = 7))
        card.addView(actionButton("TUTUP PROJECT", 0xFF54323A.toInt()) {
            draft = null
            showSceneEditor = false
            draftHistory.clear()
            keyframeSearchQuery = ""
            visibleKeyframeCount = KEYFRAME_PAGE_SIZE
            editingKeyframe = null
            selectedTimelineFrame = 0
            skeletonPreview = null
            previewPoseSampler = null
            render()
        })
        page.addView(card, lp(top = 14))
    }

    private fun restoreDraftSnapshot(current: AnimationDraft, snapshot: DraftSnapshot) {
        current.keyframes.clear()
        current.keyframes.addAll(snapshot.keyframes)
        current.translationBones.clear()
        current.translationBones.addAll(snapshot.translationBones)
        editingKeyframe = null
        selectedTimelineFrame = selectedTimelineFrame.coerceIn(0, current.frameCount - 1)
        render()
    }

    private fun selectTimelineFrame(current: AnimationDraft, requestedFrame: Int) {
        stopPreviewPlayback()
        val frame = clampTimelineFrame(requestedFrame, current.frameCount) ?: return
        selectedTimelineFrame = frame
        previewTimeline?.progress = frame
        previewFrameInput?.setText(frame.toString())
        previewFrameReadout?.text = "TIMELINE  •  FRAME $frame / " + (current.frameCount - 1)
        updateSkeletonPreview(current, frame)
    }

    private fun togglePreviewPlayback(current: AnimationDraft) {
        if (previewPlaybackAnimator?.isRunning == true) {
            stopPreviewPlayback()
            return
        }
        if (current.frameCount < 2 || current.keyframes.isEmpty()) {
            toast("Tambahkan minimal dua frame dan satu keyframe untuk memutar preview.")
            return
        }

        val playbackRange = calculatePreviewPlaybackRange(
            frameCount = current.frameCount,
            fps = current.fps,
            selectedFrame = selectedTimelineFrame
        ) ?: run {
            toast("Rentang playback tidak valid.")
            return
        }

        stopPreviewPlayback()
        val lastFrame = playbackRange.endFrame
        val animator = ValueAnimator.ofInt(playbackRange.startFrame, lastFrame).apply {
            duration = playbackRange.durationMillis
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener { running ->
                val frame = (running.animatedValue as? Int)?.coerceIn(0, lastFrame) ?: 0
                selectedTimelineFrame = frame
                previewTimeline?.let { seekBar ->
                    if (seekBar.progress != frame) seekBar.progress = frame
                }
                previewFrameReadout?.text = "TIMELINE  •  FRAME $frame / $lastFrame"
                updateSkeletonPreview(current, frame)
            }
        }
        previewPlaybackAnimator = animator
        previewPlaybackButton?.text = "■ Hentikan preview"
        animator.start()
    }

    private fun stopPreviewPlayback() {
        previewPlaybackAnimator?.cancel()
        previewPlaybackAnimator = null
        previewPlaybackButton?.text = "▶ Putar preview"
        previewFrameInput?.let { input ->
            val frameText = selectedTimelineFrame.toString()
            if (input.text.toString() != frameText) input.setText(frameText)
        }
    }

    override fun onResume() {
        super.onResume()
        skeletonPreview?.onResume()
    }

    override fun onPause() {
        stopPreviewPlayback()
        skeletonPreview?.onPause()
        super.onPause()
    }

    private fun updateSkeletonPreview(current: AnimationDraft, frame: Int) {
        val sampler = previewPoseSampler ?: AnimationPoseSampler(current.keyframes).also {
            previewPoseSampler = it
        }
        val sampled = sampler.sample(frame)
        skeletonPreview?.setBonePose(sampled.rotations, sampled.rootTranslation)
    }

    private fun openIfpPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_OPEN_IFP)
    }

    private fun openProjectPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
        }
        startActivityForResult(intent, REQUEST_OPEN_PROJECT)
    }

    private fun readProject(uri: Uri) {
        Thread {
            try {
                val output = ByteArrayOutputStream()
                contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= DraftProjectCodec.MAX_PROJECT_BYTES) {
                            "Project melebihi batas 8 MB."
                        }
                        output.write(buffer, 0, count)
                    }
                } ?: throw IllegalStateException("Project tidak dapat dibuka.")

                val project = DraftProjectCodec.decode(output.toString(Charsets.UTF_8.name()))
                runOnUiThread {
                    draft = AnimationDraft(
                        project.name,
                        project.fps,
                        project.frameCount,
                        project.keyframes.toMutableList(),
                        project.translationBones.toMutableSet()
                    )
                    draftHistory.clear()
                    keyframeSearchQuery = ""
                    visibleKeyframeCount = KEYFRAME_PAGE_SIZE
                    editingKeyframe = null
                    selectedTimelineFrame = 0
                    showSceneEditor = true
                    render()
                    toast("Project berhasil dibuka: ${project.name}")
                }
            } catch (error: Exception) {
                runOnUiThread {
                    toast("Gagal membuka project: ${error.message ?: "format tidak valid"}")
                }
            }
        }.start()
    }

    private fun makeDraftFromImportedAnimation(animation: IfpAnimation) {
        try {
            val sourceKeyframeCount = animation.boneTracks.sumOf { it.keyframes.size.toLong() }
            require(sourceKeyframeCount in 1..MAX_DRAFT_KEYFRAMES.toLong()) {
                "Animasi memiliki $sourceKeyframeCount keyframe; editor membatasi draft hingga $MAX_DRAFT_KEYFRAMES."
            }
            val imported = mutableListOf<DraftKeyframe>()
            val translationBones = mutableSetOf<String>()
            var maximumFrame = 0
            animation.boneTracks.forEach { track ->
                if (track.hasTranslation) translationBones += track.name
                val keyByFrame = linkedMapOf<Int, DraftKeyframe>()
                track.keyframes.forEach { key ->
                    require(key.cumulativeTimeSeconds.isFinite() && key.cumulativeTimeSeconds >= 0f) {
                        "Waktu keyframe pada bone '${track.name}' tidak valid."
                    }
                    val frame = (key.cumulativeTimeSeconds * 60f).roundToInt()
                    require(frame in 0 until 3000) {
                        "Waktu keyframe pada bone '${track.name}' melebihi durasi editor 3000 frame."
                    }
                    require(!keyByFrame.containsKey(frame)) {
                        "Keyframe bone '${track.name}' bertabrakan pada frame $frame dalam resolusi 60 FPS; impor dibatalkan agar data tidak hilang."
                    }
                    val angles = quaternionToEulerDegrees(
                        key.rotationX, key.rotationY, key.rotationZ, key.rotationW
                    )
                    keyByFrame[frame] = DraftKeyframe(
                        bone = track.name,
                        frame = frame,
                        rx = angles[0],
                        ry = angles[1],
                        rz = angles[2],
                        px = key.positionX,
                        py = key.positionY,
                        pz = key.positionZ
                    )
                    maximumFrame = max(maximumFrame, frame)
                }
                imported += keyByFrame.values
            }
            require(imported.isNotEmpty()) { "Animasi ini tidak memiliki keyframe." }
            require(imported.size <= MAX_DRAFT_KEYFRAMES) {
                "Animasi memiliki ${imported.size} keyframe; editor membatasi draft hingga $MAX_DRAFT_KEYFRAMES."
            }
            val safeFrameCount = (maximumFrame + 1).coerceIn(1, 3000)
            require(maximumFrame < 3000) { "Durasi animasi melebihi batas editor 3000 frame." }
            draft = AnimationDraft(animation.name.take(24), 60, safeFrameCount, imported, translationBones)
            draftHistory.clear()
            keyframeSearchQuery = ""
            visibleKeyframeCount = KEYFRAME_PAGE_SIZE
            editingKeyframe = null
            selectedTimelineFrame = 0
            showSceneEditor = true
            render()
            toast("Animasi dimuat sebagai draft. Periksa nama bone sebelum export.")
        } catch (error: Exception) {
            toast("Tidak dapat membuat draft: ${error.message ?: "data animasi tidak valid"}")
        }
    }

    private fun quaternionToEulerDegrees(x: Float, y: Float, z: Float, w: Float): FloatArray {
        val sinRollCosPitch = 2.0 * (w.toDouble() * x + y.toDouble() * z)
        val cosRollCosPitch = 1.0 - 2.0 * (x.toDouble() * x + y.toDouble() * y)
        val roll = atan2(sinRollCosPitch, cosRollCosPitch)

        val sinPitch = (2.0 * (w.toDouble() * y - z.toDouble() * x)).coerceIn(-1.0, 1.0)
        val pitch = asin(sinPitch)

        val sinYawCosPitch = 2.0 * (w.toDouble() * z + x.toDouble() * y)
        val cosYawCosPitch = 1.0 - 2.0 * (y.toDouble() * y + z.toDouble() * z)
        val yaw = atan2(sinYawCosPitch, cosYawCosPitch)

        val toDegrees = 180.0 / Math.PI
        return floatArrayOf(
            (roll * toDegrees).toFloat(),
            (pitch * toDegrees).toFloat(),
            (yaw * toDegrees).toFloat()
        )
    }

    private fun exportOriginal() {
        val bytes = loadedBytes ?: return toast("Belum ada file yang dimuat.")
        val base = loadedName.substringAfterLast('/').ifBlank { "animation.ifp" }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, if (base.endsWith(".ifp", true)) "copy_$base" else "$base.ifp")
        }
        startActivityForResult(intent, REQUEST_EXPORT_IFP)
    }

    private fun saveDraft() {
        val current = draft ?: return
        pendingProjectJson = DraftProjectCodec.encode(
            AnimationProjectData(
                name = current.name,
                fps = current.fps,
                frameCount = current.frameCount,
                keyframes = current.keyframes.toList(),
                translationBones = current.translationBones.toSet()
            )
        )

        val safeName = current.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "animation" }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "$safeName.ifpstudio.json")
        }
        startActivityForResult(intent, REQUEST_SAVE_PROJECT)
    }

    private fun exportDraftIfp() {
        val current = draft ?: return toast("Belum ada project animasi.")
        try {
            val tracks = current.keyframes
                .groupBy { it.bone }
                .map { (boneName, poses) ->
                    DraftBoneTrack(
                        name = boneName,
                        keyframes = poses.map { pose ->
                            DraftPose(
                                frame = pose.frame,
                                rotationX = pose.rx,
                                rotationY = pose.ry,
                                rotationZ = pose.rz,
                                positionX = pose.px,
                                positionY = pose.py,
                                positionZ = pose.pz
                            )
                        },
                        hasTranslation = current.translationBones.contains(boneName)
                    )
                }

            pendingIfpBytes = Anp3Writer.encode(
                blockName = "damz",
                animationName = current.name,
                fps = current.fps,
                frameCount = current.frameCount,
                tracks = tracks
            )

            val safeName = current.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "animation" }
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_TITLE, "$safeName.ifp")
            }
            startActivityForResult(intent, REQUEST_EXPORT_DRAFT)
        } catch (error: Exception) {
            pendingIfpBytes = null
            toast("Gagal membuat ANP3: ${error.message ?: "format tidak valid"}")
        }
    }

    private fun showNewProjectDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = editField("Nama animasi", "new_animation", InputType.TYPE_CLASS_TEXT)
        val frames = editField("Jumlah frame", "30", InputType.TYPE_CLASS_NUMBER)
        val fps = editField("FPS", "30", InputType.TYPE_CLASS_NUMBER)
        form.addView(name, lp(bottom = 9))
        form.addView(frames, lp(bottom = 9))
        form.addView(fps, lp(bottom = 4))

        AlertDialog.Builder(this)
            .setTitle("Project animasi baru")
            .setView(form)
            .setNegativeButton("BATAL", null)
            .setPositiveButton("BUAT") { _, _ ->
                val projectName = name.text.toString().trim()
                val frameCount = frames.text.toString().toIntOrNull()
                val frameRate = fps.text.toString().toIntOrNull()
                val validProjectName = projectName.isNotEmpty() && projectName.length <= 24 &&
                    projectName.all { it.code in 32..126 }
                if (!validProjectName || frameCount == null || frameCount !in 1..3000 ||
                    frameRate == null || frameRate !in 1..60
                ) {
                    toast("Nama harus 1-24 karakter ASCII, frame 1-3000, dan FPS 1-60.")
                } else {
                    draft = AnimationDraft(projectName, frameRate, frameCount)
                    draftHistory.clear()
                    keyframeSearchQuery = ""
                    visibleKeyframeCount = KEYFRAME_PAGE_SIZE
                    editingKeyframe = null
                    selectedTimelineFrame = 0
                    showSceneEditor = true
                    render()
                }
            }
            .show()
    }

    @Deprecated("Uses the Storage Access Framework result callback for broad Android compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return

        when (requestCode) {
            REQUEST_OPEN_IFP -> readSelectedFile(uri)
            REQUEST_EXPORT_IFP -> writeBytes(uri, loadedBytes, "File salinan berhasil diekspor.")
            REQUEST_SAVE_PROJECT -> writeBytes(
                uri,
                pendingProjectJson?.toByteArray(Charsets.UTF_8),
                "Project berhasil disimpan."
            )
            REQUEST_OPEN_PROJECT -> readProject(uri)
            REQUEST_EXPORT_DRAFT -> {
                writeBytes(uri, pendingIfpBytes, "File ANP3 berhasil diekspor. Uji di GTA SA Android sebelum digunakan.")
                pendingIfpBytes = null
            }
        }
    }

    private fun readSelectedFile(uri: Uri) {
        Thread {
            try {
                val input = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("File tidak dapat dibuka.")
                val output = ByteArrayOutputStream()
                input.use { stream ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_FILE_BYTES) {
                            throw IllegalArgumentException("Ukuran file melebihi 128 MB.")
                        }
                        output.write(buffer, 0, count)
                    }
                }
                val bytes = output.toByteArray()
                val report = IfpParser.inspect(bytes)
                runOnUiThread {
                    loadedBytes = bytes
                    loadedReport = report
                    loadedName = uri.lastPathSegment?.substringAfterLast(':') ?: "animation.ifp"
                    render()
                    toast("File berhasil dimuat.")
                }
            } catch (error: Exception) {
                runOnUiThread { toast("Gagal membaca file: ${error.message ?: "error"}") }
            }
        }.start()
    }

    private fun writeBytes(uri: Uri, bytes: ByteArray?, successMessage: String) {
        if (bytes == null) return toast("Tidak ada data untuk disimpan.")
        Thread {
            try {
                contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) }
                    ?: throw IllegalStateException("Lokasi penyimpanan tidak dapat dibuka.")
                runOnUiThread { toast(successMessage) }
            } catch (error: Exception) {
                runOnUiThread { toast("Gagal menyimpan: ${error.message ?: "error"}") }
            }
        }.start()
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(15), dp(15), dp(15))
        background = rounded(PANEL, 18)
    }

    private fun text(
        value: String,
        size: Int,
        color: Int,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun editField(hintText: String, initial: String, inputMode: Int): EditText =
        EditText(this).apply {
            hint = hintText
            setText(initial)
            textSize = 14f
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            inputType = inputMode
            setSingleLine(true)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(0xFF273341.toInt(), 10)
        }

    private fun actionButton(
        label: String,
        color: Int,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (color == ACCENT) BG else TEXT)
        background = rounded(color, 12)
        setPadding(dp(10), dp(4), dp(10), dp(4))
        minHeight = dp(48)
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun lp(
        top: Int = 0,
        bottom: Int = 0
    ): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun formatBytes(size: Int): String = when {
        size >= 1024 * 1024 -> String.format("%.2f MB", size / (1024f * 1024f))
        size >= 1024 -> String.format("%.1f KB", size / 1024f)
        else -> "$size B"
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
