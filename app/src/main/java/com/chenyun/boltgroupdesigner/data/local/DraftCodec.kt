package com.chenyun.boltgroupdesigner.data.local

import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.domain.calculation.PreloadMode
import com.chenyun.boltgroupdesigner.domain.model.*
import com.chenyun.boltgroupdesigner.domain.validation.*
import org.json.JSONArray
import org.json.JSONObject

object DraftCodec {
    fun encode(d: DesignInput) = JSONObject().apply {
        put("name", d.name)
        put("connection", d.connection.name)
        put("layout", d.layout.name)
        put("fields", JSONObject(d.fields.mapKeys { it.key.name }))
        put("coords", JSONArray(d.custom.map { JSONObject().put("x", it.x).put("y", it.y) }))
        put("bolt", d.bolt)
        put("grade", d.grade)
        put("threaded", d.threaded)
        put("customArea", d.customArea)
        put("useReference", d.useReference)
        put("forceUnit", d.forceUnit.name)
        put("momentUnit", d.momentUnit.name)
        put("lengthUnit", d.lengthUnit.name)
        put("referenceFrame", d.referenceFrame.name)
        put("tensionAreaMode", d.tensionAreaMode.name)
        put("confirmSameSection", d.confirmSameSection)
        put("schema", 2)
        put("joint", JSONObject().apply {
            put("values", JSONObject(d.joint.values.mapKeys { it.key.name }))
            put("layers", JSONArray(d.joint.layers.map { JSONObject(it.mapKeys { entry -> entry.key.name }) }))
            put("end", d.joint.end.name)
            put("preloadEnabled", d.joint.preloadEnabled)
            put("preloadMode", d.joint.preloadMode.name)
            put("memberModel", d.joint.memberModel.name)
            put("equalPlanes", d.joint.equalPlanes)
            put("coaxial", d.joint.coaxial)
            put("customBolt", d.joint.customBolt)
            put("pitchIndex", d.joint.pitchIndex)
        })
    }

    fun decode(json: JSONObject): DesignInput {
        val defaults = DesignInput()
        val values = json.optJSONObject("fields")
        val coords = json.optJSONArray("coords")
        return DesignInput(
            name = json.optString("name", defaults.name),
            connection = Connection.entries.firstOrNull { it.name == json.optString("connection") } ?: defaults.connection,
            layout = Layout.entries.firstOrNull { it.name == json.optString("layout") } ?: defaults.layout,
            fields = Field.entries.mapNotNull { if (values?.has(it.name) == true) it to values.getString(it.name) else null }.toMap(),
            custom = coords?.let { array ->
                (0 until array.length().coerceAtMost(200)).mapNotNull { i ->
                    array.optJSONObject(i)?.let { CoordinateInput(it.optString("x"), it.optString("y")) }
                }
            } ?: defaults.custom,
            bolt = json.optInt("bolt", defaults.bolt).coerceIn(MetricBolts.sizes.indices),
            grade = json.optInt("grade", defaults.grade).coerceIn(MetricBolts.grades.indices),
            threaded = json.optBoolean("threaded"),
            customArea = json.optBoolean("customArea"),
            useReference = json.optBoolean("useReference"),
            lengthUnit = if (json.optString("lengthUnit") == Units.Metre.name) Units.Metre else defaults.lengthUnit,
            referenceFrame = ReferenceFrame.entries.firstOrNull { it.name == json.optString("referenceFrame") } ?: defaults.referenceFrame,
            tensionAreaMode = TensionAreaMode.entries.firstOrNull { it.name == json.optString("tensionAreaMode") } ?: defaults.tensionAreaMode,
            confirmSameSection = json.optBoolean("confirmSameSection"),
            joint = decodeJoint(json.optJSONObject("joint")),
            forceUnit = if (json.optString("forceUnit") == Units.Newton.name) Units.Newton else defaults.forceUnit,
            momentUnit = if (json.optString("momentUnit") == Units.NewtonMillimetre.name) Units.NewtonMillimetre else defaults.momentUnit,
        )
    }

    private fun decodeJoint(json: JSONObject?): JointDraft {
        if (json == null) return JointDraft()
        val defaults = JointDraft()
        val fields = json.optJSONObject("values")
        val layers = json.optJSONArray("layers")
        return JointDraft(
            values = JointField.entries.mapNotNull { key ->
                if (fields?.has(key.name) == true) key to fields.optString(key.name) else null
            }.toMap(),
            layers = (0 until (layers?.length() ?: 0).coerceAtMost(20)).mapNotNull { i ->
                layers?.optJSONObject(i)?.let { layer ->
                    LayerField.entries.mapNotNull { key ->
                        if (layer.has(key.name)) key to layer.optString(key.name) else null
                    }.toMap()
                }
            },
            end = FastenerEnd.entries.firstOrNull { it.name == json.optString("end") } ?: defaults.end,
            preloadEnabled = json.optBoolean("preloadEnabled"),
            preloadMode = PreloadMode.entries.firstOrNull { it.name == json.optString("preloadMode") } ?: defaults.preloadMode,
            memberModel = MemberModel.entries.firstOrNull { it.name == json.optString("memberModel") } ?: defaults.memberModel,
            equalPlanes = json.optBoolean("equalPlanes"),
            coaxial = json.optBoolean("coaxial"),
            customBolt = json.optBoolean("customBolt"),
            pitchIndex = json.optInt("pitchIndex", 0).coerceAtLeast(0),
        )
    }
}
