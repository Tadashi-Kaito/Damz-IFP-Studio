package net.damz.ifpstudio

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
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

private data class DraftKeyframe(
    val bone: String,
    val frame: Int,
    val rx: Float,
    val ry: Float,
    val rz: Float
)

private data class AnimationDraft(
    val name: String,
    val fps: Int,
    val frameCount: Int,
    val keyframes: MutableList<DraftKeyframe> = mutableListOf()
)

class MainActivity : Activity() {
    private lateinit var page: LinearLayout
    private var loadedBytes: ByteArray? = null
    private var loadedName: String = ""
    private var loadedReport: IfpReport? = null
    private var draft: AnimationDraft? = null
    private var pendingProjectJson: String? = null
    private var pendingIfpBytes: ByteArray? = null

    companion object {
        private const val REQUEST_OPEN_IFP = 1001
        private const val REQUEST_EXPORT_IFP = 1002
        private const val REQUEST_SAVE_PROJECT = 1003
        private const val REQUEST_EXPORT_DRAFT = 1004
        private const val MAX_FILE_BYTES = 128 * 1024 * 1024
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

        page.addView(text("DAMZ / MODDING TOOLS", 12, ACCENT, true), lp(bottom = 5))
        page.addView(text("IFP STUDIO", 29, TEXT, true), lp(bottom = 2))
        page.addView(text("Android • GTA San Andreas • v0.1 alpha", 13, MUTED), lp(bottom = 18))

        val intro = panel()
        intro.addView(text("Animation workshop", 18, TEXT, true), lp(bottom = 7))
        intro.addView(text(
            "Import file IFP, inspect struktur ANP3, atau buat draft animasi berbasis bone dan keyframe. Semua proses file dilakukan lokal di perangkat.",
            14, MUTED
        ), lp())
        page.addView(intro, lp(bottom = 14))

        page.addView(actionButton("IMPORT FILE IFP", ACCENT) { openIfpPicker() }, lp(bottom = 8))
        page.addView(actionButton("BUAT PROJECT ANIMASI", 0xFF2A3948.toInt()) { showNewProjectDialog() }, lp(bottom = 8))

        if (loadedReport != null) renderImportedFile(loadedReport!!)
        if (draft != null) renderDraft(draft!!)

        page.addView(text(
            "Catatan alpha: ekspor ulang file yang diimpor mempertahankan byte aslinya. Exporter ANP3 alpha menghasilkan track rotasi terkompresi; validasi langsung di GTA SA Android tetap diperlukan.",
            11, MUTED
        ), lp(top = 18))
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
        val card = panel()
        card.addView(text("ANIMATION DRAFT", 11, ACCENT, true), lp(bottom = 7))
        card.addView(text(current.name, 19, TEXT, true), lp(bottom = 3))
        card.addView(text("${current.frameCount} frames  •  ${current.fps} FPS  •  ${current.frameCount.toFloat() / current.fps} detik", 12, MUTED), lp(bottom = 14))

        card.addView(text("Tambah keyframe rotasi bone", 14, TEXT, true), lp(bottom = 4))
        card.addView(text("Gunakan nama bone/frame yang sama persis dengan skeleton DFF yang dipakai GTA SA.", 11, MUTED), lp(bottom = 8))
        val boneNameInput = editField("Nama bone (maks. 24 karakter ASCII)", "Root", InputType.TYPE_CLASS_TEXT)
        card.addView(boneNameInput, lp(bottom = 8))

        val frameInput = editField("Frame (0-${current.frameCount - 1})", "0", InputType.TYPE_CLASS_NUMBER)
        card.addView(frameInput, lp(bottom = 7))

        val rotationRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val decimalInput = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED or InputType.TYPE_NUMBER_FLAG_DECIMAL
        val rx = editField("Rot X°", "0", decimalInput)
        val ry = editField("Rot Y°", "0", decimalInput)
        val rz = editField("Rot Z°", "0", decimalInput)
        rotationRow.addView(rx, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        rotationRow.addView(ry, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(5) })
        rotationRow.addView(rz, LinearLayout.LayoutParams(0, dp(48), 1f))
        card.addView(rotationRow, lp(bottom = 9))

        card.addView(actionButton("TAMBAH KEYFRAME", ACCENT) {
            val frame = frameInput.text.toString().toIntOrNull()
            val x = rx.text.toString().toFloatOrNull()
            val y = ry.text.toString().toFloatOrNull()
            val z = rz.text.toString().toFloatOrNull()
            val boneName = boneNameInput.text.toString().trim()
            val validBoneName = boneName.isNotEmpty() && boneName.length <= 24 && boneName.all { it.code in 32..126 }
            if (!validBoneName) {
                toast("Nama bone harus 1-24 karakter ASCII.")
            } else if (frame == null || frame !in 0 until current.frameCount || x == null || y == null || z == null) {
                toast("Periksa frame dan nilai rotasi.")
            } else {
                current.keyframes += DraftKeyframe(boneName, frame, x, y, z)
                current.keyframes.sortWith(compareBy<DraftKeyframe> { it.bone }.thenBy { it.frame })
                render()
            }
        }, lp(bottom = 12))

        card.addView(text("KEYFRAMES  •  ${current.keyframes.size}", 13, TEXT, true), lp(bottom = 6))
        if (current.keyframes.isEmpty()) {
            card.addView(text("Belum ada keyframe. Pilih bone dan tambahkan pose pertama.", 12, MUTED), lp(bottom = 8))
        } else {
            current.keyframes.forEachIndexed { index, key ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val details = text(
                    "F${key.frame}  ${key.bone}\nX ${key.rx}   Y ${key.ry}   Z ${key.rz}",
                    12, TEXT
                )
                row.addView(details, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val remove = actionButton("HAPUS", 0xFF54323A.toInt()) {
                    current.keyframes.removeAt(index)
                    render()
                }
                row.addView(remove, LinearLayout.LayoutParams(dp(82), dp(42)))
                card.addView(row, lp(bottom = 7))
            }
        }

        card.addView(text(
            "Draft menyimpan pose rotasi Euler. Export ANP3 alpha mengubahnya menjadi quaternion terkompresi (rotation-only); translasi root, preview skeleton 3D, interpolasi visual, dan edit track hasil import belum tersedia.",
            11, MUTED
        ), lp(top = 10, bottom = 10))
        card.addView(actionButton("SIMPAN PROJECT (.JSON)", 0xFF2A3948.toInt()) { saveDraft() }, lp(bottom = 7))
        card.addView(actionButton("EXPORT ANP3 IFP (EKSPERIMENTAL)", ACCENT) { exportDraftIfp() }, lp(bottom = 7))
        card.addView(actionButton("TUTUP PROJECT", 0xFF54323A.toInt()) {
            draft = null
            render()
        })
        page.addView(card, lp(top = 14))
    }

    private fun openIfpPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_OPEN_IFP)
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
        val keyframes = JSONArray()
        current.keyframes.forEach { key ->
            keyframes.put(
                JSONObject()
                    .put("bone", key.bone)
                    .put("frame", key.frame)
                    .put("rotationX", key.rx.toDouble())
                    .put("rotationY", key.ry.toDouble())
                    .put("rotationZ", key.rz.toDouble())
            )
        }
        pendingProjectJson = JSONObject()
            .put("format", "DamzIFPStudioProject")
            .put("version", 1)
            .put("name", current.name)
            .put("fps", current.fps)
            .put("frameCount", current.frameCount)
            .put("keyframes", keyframes)
            .toString(2)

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
                                rotationZ = pose.rz
                            )
                        }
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
                if (projectName.isBlank() || frameCount == null || frameCount !in 1..3000 ||
                    frameRate == null || frameRate !in 1..120
                ) {
                    toast("Nama, frame (1-3000), atau FPS (1-120) tidak valid.")
                } else {
                    draft = AnimationDraft(projectName, frameRate, frameCount)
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
