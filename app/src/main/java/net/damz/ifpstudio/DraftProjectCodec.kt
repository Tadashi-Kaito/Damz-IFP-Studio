package net.damz.ifpstudio

import org.json.JSONArray
import org.json.JSONObject

internal data class AnimationProjectData(
    val name: String,
    val fps: Int,
    val frameCount: Int,
    val keyframes: List<DraftKeyframe>,
    val translationBones: Set<String>
)

/**
 * Versioned JSON codec for editable IFP Studio projects.
 *
 * Version 1 projects without translation fields remain readable. Version 2
 * stores optional per-track translation values and translation track names.
 */
internal object DraftProjectCodec {
    const val MAX_PROJECT_BYTES = 8 * 1024 * 1024
    private const val MAX_KEYFRAMES = 20_000
    private const val CURRENT_VERSION = 2
    private const val FORMAT = "DamzIFPStudioProject"

    fun encode(project: AnimationProjectData): String {
        validate(project)
        val keyframes = JSONArray()
        project.keyframes.forEach { key ->
            keyframes.put(
                JSONObject()
                    .put("bone", key.bone)
                    .put("frame", key.frame)
                    .put("rotationX", key.rx.toDouble())
                    .put("rotationY", key.ry.toDouble())
                    .put("rotationZ", key.rz.toDouble())
                    .put("positionX", key.px.toDouble())
                    .put("positionY", key.py.toDouble())
                    .put("positionZ", key.pz.toDouble())
            )
        }
        val translations = JSONArray()
        project.translationBones.sorted().forEach { translations.put(it) }

        val encoded = JSONObject()
            .put("format", FORMAT)
            .put("version", CURRENT_VERSION)
            .put("name", project.name)
            .put("fps", project.fps)
            .put("frameCount", project.frameCount)
            .put("keyframes", keyframes)
            .put("translationBones", translations)
            .toString(2)

        require(encoded.toByteArray(Charsets.UTF_8).size <= MAX_PROJECT_BYTES) {
            "Project hasil export melebihi batas 8 MB."
        }
        return encoded
    }

    fun decode(jsonText: String): AnimationProjectData {
        require(jsonText.toByteArray(Charsets.UTF_8).size <= MAX_PROJECT_BYTES) {
            "Project melebihi batas 8 MB."
        }
        val json = JSONObject(jsonText)
        require(json.optString("format") == FORMAT) {
            "File bukan project Damz IFP Studio."
        }
        val version = requiredInt(json, "version")
        require(version in 1..CURRENT_VERSION) { "Versi project tidak didukung." }

        val name = json.getString("name").trim()
        val fps = requiredInt(json, "fps")
        val frameCount = requiredInt(json, "frameCount")
        require(validName(name)) {
            "Nama animasi harus 1-24 karakter ASCII."
        }
        require(fps in 1..60) { "FPS project harus 1-60." }
        require(frameCount in 1..3000) { "Durasi project harus 1-3000 frame." }

        val sourceKeys = json.getJSONArray("keyframes")
        require(sourceKeys.length() <= MAX_KEYFRAMES) {
            "Project memiliki terlalu banyak keyframe (maks. $MAX_KEYFRAMES)."
        }
        val loadedKeys = ArrayList<DraftKeyframe>(sourceKeys.length())
        val uniqueFrames = mutableSetOf<Pair<String, Int>>()
        for (index in 0 until sourceKeys.length()) {
            val item = sourceKeys.getJSONObject(index)
            val bone = item.getString("bone").trim()
            val frame = requiredInt(item, "frame")
            val rx = requiredFloat(item, "rotationX")
            val ry = requiredFloat(item, "rotationY")
            val rz = requiredFloat(item, "rotationZ")
            val px = optionalFloat(item, "positionX", 0f)
            val py = optionalFloat(item, "positionY", 0f)
            val pz = optionalFloat(item, "positionZ", 0f)

            require(validName(bone)) { "Nama bone pada keyframe $index tidak valid." }
            require(frame in 0 until frameCount) {
                "Frame $frame berada di luar durasi project."
            }
            require(uniqueFrames.add(bone to frame)) {
                "Project memiliki keyframe ganda untuk bone '$bone' pada frame $frame."
            }
            loadedKeys += DraftKeyframe(bone, frame, rx, ry, rz, px, py, pz)
        }

        val translationArray = if (json.has("translationBones")) {
            json.getJSONArray("translationBones")
        } else {
            JSONArray()
        }
        val translationBones = mutableSetOf<String>()
        for (index in 0 until translationArray.length()) {
            val bone = translationArray.getString(index).trim()
            require(validName(bone)) {
                "Nama bone translasi pada project tidak valid."
            }
            require(translationBones.add(bone)) {
                "Project memiliki nama bone translasi duplikat: '$bone'."
            }
        }
        require(translationBones.all { boneName -> loadedKeys.any { it.bone == boneName } }) {
            "Project menandai translasi pada bone yang tidak memiliki keyframe."
        }

        val result = AnimationProjectData(name, fps, frameCount, loadedKeys, translationBones)
        validate(result)
        return result
    }

    private fun validate(project: AnimationProjectData) {
        require(validName(project.name)) { "Nama animasi harus 1-24 karakter ASCII." }
        require(project.fps in 1..60) { "FPS project harus 1-60." }
        require(project.frameCount in 1..3000) { "Durasi project harus 1-3000 frame." }
        require(project.keyframes.size <= MAX_KEYFRAMES) {
            "Project memiliki terlalu banyak keyframe (maks. $MAX_KEYFRAMES)."
        }
        val uniqueFrames = mutableSetOf<Pair<String, Int>>()
        project.keyframes.forEachIndexed { index, key ->
            require(validName(key.bone)) { "Nama bone pada keyframe $index tidak valid." }
            require(key.frame in 0 until project.frameCount) {
                "Frame ${key.frame} berada di luar durasi project."
            }
            require(uniqueFrames.add(key.bone to key.frame)) {
                "Project memiliki keyframe ganda untuk bone '${key.bone}' pada frame ${key.frame}."
            }
            require(
                key.rx.isFinite() && key.ry.isFinite() && key.rz.isFinite() &&
                    key.px.isFinite() && key.py.isFinite() && key.pz.isFinite()
            ) {
                "Rotasi atau translasi pada keyframe $index tidak valid."
            }
        }
        require(project.translationBones.all { boneName ->
            validName(boneName) && project.keyframes.any { it.bone == boneName }
        }) {
            "Project menandai translasi pada bone yang tidak valid atau tidak memiliki keyframe."
        }
    }

    private fun validName(value: String): Boolean =
        value.isNotEmpty() && value.length <= 24 && value.all { it.code in 32..126 }

    private fun requiredInt(json: JSONObject, key: String): Int {
        val value = json.getDouble(key)
        require(value.isFinite() && value % 1.0 == 0.0 &&
            value >= Int.MIN_VALUE.toDouble() && value <= Int.MAX_VALUE.toDouble()
        ) {
            "Nilai '$key' harus berupa bilangan bulat."
        }
        return value.toInt()
    }

    private fun requiredFloat(json: JSONObject, key: String): Float {
        val value = json.getDouble(key).toFloat()
        require(value.isFinite()) { "Nilai '$key' tidak valid." }
        return value
    }

    private fun optionalFloat(json: JSONObject, key: String, default: Float): Float =
        if (json.has(key)) requiredFloat(json, key) else default
}
