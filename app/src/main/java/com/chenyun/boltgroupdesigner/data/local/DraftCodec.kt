package com.chenyun.boltgroupdesigner.data.local

import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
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
            forceUnit = if (json.optString("forceUnit") == Units.Newton.name) Units.Newton else defaults.forceUnit,
            momentUnit = if (json.optString("momentUnit") == Units.NewtonMillimetre.name) Units.NewtonMillimetre else defaults.momentUnit,
        )
    }
}
