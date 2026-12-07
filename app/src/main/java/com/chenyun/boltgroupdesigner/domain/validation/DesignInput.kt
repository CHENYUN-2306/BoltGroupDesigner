package com.chenyun.boltgroupdesigner.domain.validation

import com.chenyun.boltgroupdesigner.domain.calculation.BoltGroupCalculator
import com.chenyun.boltgroupdesigner.domain.model.*
import java.math.BigDecimal
import kotlin.math.*

enum class Field(val label: String, val initial: String = "0") {
    Rows("行数", "2"), Columns("列数／每行数量", "2"), Count("螺栓数量", "4"),
    Dx("X 向间距／列间距", "50"), Dy("Y 向间距／排间距", "50"), Edge("连接板边距", "20"),
    Diameter("分布圆直径", "100"), Angle("角度", "0"), Offset("交错偏移量", "25"),
    Area("有效剪切面积（mm²）", ""), Source("剪切面积来源", ""), Allowable("许用剪应力（MPa，可选）", ""),
    Fx("Fx · X 方向力"), Fy("Fy · Y 方向力"), Fz("Fz · Z 方向力"),
    Mx("Mx · 绕 X 轴"), My("My · 绕 Y 轴"), Mz("Mz · 绕 Z 轴"),
    RefX("作用点 X"), RefY("作用点 Y"), RefZ("作用点 Z"),
    TensionArea("有效拉伸面积（mm²）", ""), TensionSource("拉伸面积来源", ""),
    AllowableTension("许用拉应力（MPa，可选）", ""), AllowableEquivalent("许用等效应力（MPa，可选）", "")
}

val forceFields = listOf(Field.Fx, Field.Fy, Field.Fz)
val momentFields = listOf(Field.Mx, Field.My, Field.Mz)
val referenceFields = listOf(Field.RefX, Field.RefY, Field.RefZ)
val lengthFields = listOf(Field.Dx, Field.Dy, Field.Edge, Field.Diameter, Field.Offset) + referenceFields
enum class TensionAreaMode(val label: String) {
    Thread("近似螺纹拉伸应力面积"), Shank("公称杆部面积"), Custom("自定义有效面积")
}
data class CoordinateInput(val x: String = "0", val y: String = "0")
data class DesignInput(
    val name: String = "未命名项目",
    val connection: Connection = Connection.Bearing,
    val layout: Layout = Layout.Rectangular,
    val fields: Map<Field, String> = emptyMap(),
    val custom: List<CoordinateInput> = listOf(CoordinateInput()),
    val bolt: Int = 5,
    val grade: Int = 5,
    val threaded: Boolean = false,
    val customArea: Boolean = false,
    val useReference: Boolean = false,
    val forceUnit: Units = Units.Kilonewton,
    val momentUnit: Units = Units.NewtonMetre,
    val lengthUnit: Units = Units.Millimetre,
    val referenceFrame: ReferenceFrame = ReferenceFrame.Global,
    val tensionAreaMode: TensionAreaMode = TensionAreaMode.Thread,
    val confirmSameSection: Boolean = false,
    val joint: JointDraft = JointDraft(),
) {
    operator fun get(field: Field) = fields[field] ?: field.initial
    fun with(field: Field, value: String) = copy(fields = fields + (field to value))

    fun withUnit(unit: Units): DesignInput {
        val (old, active) = when (unit) {
            Units.Newton, Units.Kilonewton -> forceUnit to forceFields
            Units.NewtonMillimetre, Units.NewtonMetre -> momentUnit to momentFields
            Units.Millimetre, Units.Metre -> lengthUnit to lengthFields
        }
        if (unit == old) return this
        val ratio = BigDecimal.valueOf(old.factor / unit.factor)
        fun convert(raw: String): String {
            val value = raw.trim().toBigDecimalOrNull() ?: return raw
            val double = value.toDouble()
            if (!double.isFinite()) return raw
            if (double == 0.0) return "0"
            val converted = value.multiply(ratio).stripTrailingZeros()
            return converted.toPlainString().takeIf { it.length <= 128 } ?: converted.toString()
        }
        val updated = active.fold(this) { draft, field -> draft.with(field, convert(draft[field])) }
        return when (unit) {
            Units.Newton, Units.Kilonewton -> updated.copy(forceUnit = unit, joint = joint.converted(JointUnit.Force, ::convert))
            Units.NewtonMillimetre, Units.NewtonMetre -> updated.copy(momentUnit = unit, joint = joint.converted(JointUnit.Moment, ::convert))
            Units.Millimetre, Units.Metre -> updated.copy(lengthUnit = unit, joint = joint.converted(JointUnit.Length, ::convert),
                custom = custom.map { CoordinateInput(convert(it.x), convert(it.y)) })
        }
    }

}

data class Geometry(val points: List<Point>, val edge: Double, val errors: Map<String, String>)

class InputReader(private val draft: DesignInput) {
    val errors = linkedMapOf<String, String>()

    fun number(key: String, raw: String, min: Double, max: Double): Double? {
        val value = raw.trim().toBigDecimalOrNull()?.toDouble()
        if (value == null || !value.isFinite() || value !in min..max) {
            errors[key] = if (raw.isBlank()) "请输入数值" else "请输入范围内的有限数值（$min ～ $max）"
            return null
        }
        return value
    }

    fun number(field: Field, min: Double, max: Double) = number(field.name, draft[field], min, max)

    fun length(key: String, raw: String, min: Double, max: Double): Double? {
        val factor = draft.lengthUnit.factor
        return number(key, raw, min / factor, max / factor)?.times(factor)
    }

    fun length(field: Field, min: Double, max: Double) = length(field.name, draft[field], min, max)

    fun count(field: Field): Int {
        val n = draft[field].trim().toIntOrNull()
        if (n == null || n !in 1..BoltGroupCalculator.MAX_BOLTS) {
            errors[field.name] = "请输入 1～200 的整数"
            return 0
        }
        return n
    }
}

fun geometryFields(layout: Layout): List<Field> = when (layout) {
    Layout.Rectangular -> listOf(Field.Rows, Field.Columns, Field.Dx, Field.Dy)
    Layout.Circular -> listOf(Field.Count, Field.Diameter, Field.Angle)
    Layout.Single -> listOf(Field.Count, Field.Dx, Field.Angle)
    Layout.DoubleRow -> listOf(Field.Columns, Field.Dx, Field.Dy)
    Layout.Staggered -> listOf(Field.Rows, Field.Columns, Field.Dx, Field.Dy, Field.Offset)
    Layout.Custom -> emptyList()
} + Field.Edge

fun geometry(draft: DesignInput): Geometry {
    val reader = InputReader(draft)
    val edge = reader.length(Field.Edge, 0.0, 100_000.0) ?: 0.0
    fun length(field: Field) = reader.length(field, 0.001, 100_000.0) ?: 0.0
    fun angle() = (reader.number(Field.Angle, -360.0, 360.0) ?: 0.0) * PI / 180.0
    val points = when (draft.layout) {
        Layout.Circular -> {
            val n = reader.count(Field.Count)
            val r = length(Field.Diameter) / 2
            val start = angle()
            List(n) { i ->
                val a = start + 2 * PI * i / n
                Point(r * cos(a), r * sin(a))
            }
        }
        Layout.Single -> {
            val n = reader.count(Field.Count)
            val pitch = length(Field.Dx)
            val a = angle()
            List(n) { i -> Point(i * pitch * cos(a), i * pitch * sin(a)) }
        }
        Layout.Rectangular, Layout.DoubleRow, Layout.Staggered -> {
            val rows = if (draft.layout == Layout.DoubleRow) 2 else reader.count(Field.Rows)
            val columns = reader.count(Field.Columns)
            val dx = length(Field.Dx)
            val dy = length(Field.Dy)
            val offset = if (draft.layout == Layout.Staggered) {
                reader.length(Field.Offset, 0.001, dx.coerceAtLeast(0.001)) ?: 0.0
            } else 0.0
            if (rows * columns > BoltGroupCalculator.MAX_BOLTS) {
                reader.errors[Field.Columns.name] = "螺栓总数最多 200"
                emptyList()
            } else List(rows * columns) { i ->
                val row = i / columns
                Point((i % columns) * dx + (row % 2) * offset, row * dy)
            }
        }
        Layout.Custom -> {
            if (draft.custom.isEmpty()) reader.errors["geometry"] = "请至少添加一个螺栓"
            draft.custom.mapIndexedNotNull { i, value ->
                val max = BoltGroupCalculator.MAX_COORDINATE
                val x = reader.length("x$i", value.x, -max, max)
                val y = reader.length("y$i", value.y, -max, max)
                if (x != null && y != null) Point(x, y) else null
            }
        }
    }
    if (reader.errors.isEmpty()) {
        if (points.any { abs(it.x) > BoltGroupCalculator.MAX_COORDINATE || abs(it.y) > BoltGroupCalculator.MAX_COORDINATE }) {
            reader.errors["geometry"] = "自动生成的坐标超出 ±1,000,000 mm，请缩短间距或减少数量"
        }
        if (draft.layout == Layout.Custom) points.forEachIndexed { i, p ->
            if ((0 until i).any { p.distance(points[it]) < 1e-9 }) reader.errors["x$i"] = "此螺栓坐标重复"
        }
    }
    return Geometry(if (reader.errors.isEmpty()) points else emptyList(), edge, reader.errors)
}

fun geometryWarnings(geometry: Geometry, diameter: Double): List<String> = buildList {
    if (geometry.points.isEmpty()) return@buildList
    if (geometry.edge <= diameter / 2) add("板边距小于或等于公称半径，孔边净距需核查。")
    if (geometry.points.indices.any { i ->
        (0 until i).any { j -> geometry.points[i].distance(geometry.points[j]) <= diameter }
    }) add("部分中心距小于或等于公称直径，请核查孔位与布置。")
}

data class LoadInput(val loads: Loads?, val errors: Map<String, String>)

fun loads(draft: DesignInput): LoadInput {
    val spatial = spatialLoads(draft)
    val load = spatial.load ?: return LoadInput(null, spatial.errors)
    val errors = linkedMapOf<String, String>()
    listOf(Field.Fz to load.force.z, Field.Mx to load.moment.x, Field.My to load.moment.y).forEach { (field, value) ->
        if (value != 0.0) errors[field.name] = "平面剪力模型要求该分量为 0"
    }
    val reference = load.reference?.coordinates?.let { Point(it.x, it.y) }
    return LoadInput(Loads(load.force.x, load.force.y, load.force.z, load.moment.x, load.moment.y, load.moment.z, reference)
        .takeIf { errors.isEmpty() }, errors)
}


data class SpatialLoadInput(val load: SpatialLoad?, val errors: Map<String, String>)

fun spatialLoads(draft: DesignInput): SpatialLoadInput {
    val reader = InputReader(draft)
    fun read(field: Field, unit: Units): Double {
        val bound = BoltGroupCalculator.MAX_LOAD / unit.factor
        return (reader.number(field, -bound, bound) ?: 0.0) * unit.factor
    }
    val limit = BoltGroupCalculator.MAX_COORDINATE
    fun coordinate(field: Field) = reader.length(field, -limit, limit) ?: 0.0
    val reference = if (!draft.useReference) null else LoadReferencePoint(
        Vector3(coordinate(Field.RefX), coordinate(Field.RefY), coordinate(Field.RefZ)), draft.referenceFrame,
    )
    val load = SpatialLoad(
        Vector3(read(Field.Fx, draft.forceUnit), read(Field.Fy, draft.forceUnit), read(Field.Fz, draft.forceUnit)),
        Vector3(read(Field.Mx, draft.momentUnit), read(Field.My, draft.momentUnit), read(Field.Mz, draft.momentUnit)),
        reference,
    )
    return SpatialLoadInput(load.takeIf { reader.errors.isEmpty() }, reader.errors)
}
