package com.chenyun.boltgroupdesigner.ui.design

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chenyun.boltgroupdesigner.data.local.*
import com.chenyun.boltgroupdesigner.data.repository.StoredProject
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import com.chenyun.boltgroupdesigner.data.repository.ProjectRepository
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.data.standards.BoltAllowablePreset
import com.chenyun.boltgroupdesigner.domain.calculation.*
import com.chenyun.boltgroupdesigner.domain.model.AllowableStresses
import com.chenyun.boltgroupdesigner.domain.model.SectionProperties
import com.chenyun.boltgroupdesigner.domain.model.Connection
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.*

class DesignViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(application)
    var draft by mutableStateOf(repository.loadDraft())
        private set
    var step by mutableStateOf(0)
    var result by mutableStateOf<SpatialResult?>(null)
        private set
    var jointResult by mutableStateOf<JointResult?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    private var computation: Job? = null
    private var calculationId = 0
    var failure by mutableStateOf<String?>(null)
        private set
    private val settingsStore = SettingsStore(application)
    var settings by mutableStateOf(UserSettings())
        private set
    init { viewModelScope.launch { settingsStore.values.collect { settings = it } } }
    var projects by mutableStateOf(repository.projects(false))
        private set
    var history by mutableStateOf(repository.projects(true))
        private set
    var resultTab by mutableStateOf(0)
    var selectedBolt by mutableStateOf(1)
    var sceneFullscreen by mutableStateOf(false)
    private var debounce: Job? = null

    fun update(value: DesignInput) {
        if (value == draft) return
        cancelCalculation()
        draft = value
        repository.saveDraft(value)
        jointResult = null
        result = null
        failure = null
        queueLive()
    }

    fun changeUnit(unit: Units) {
        val value = draft.withUnit(unit)
        if (value == draft) return
        draft = value
        repository.saveDraft(value)
    }

    fun defaultUnit(unit: Units) { viewModelScope.launch { settingsStore.setUnit(unit) } }
    fun precision(value: Int) { viewModelScope.launch { settingsStore.setPrecision(value) } }
    fun theme(mode: ThemeMode) { viewModelScope.launch { settingsStore.setTheme(mode) } }
    fun liveMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setLive(enabled) }
        if (enabled) queueLive(force = true) else debounce?.cancel()
    }

    private fun queueLive(force: Boolean = false) {
        debounce?.cancel()
        if (settings.live || force) debounce = viewModelScope.launch {
            delay(650)
            calculate(automatic = true) { }
        }
    }

    fun saveProject(name: String) {
        val snapshot = draft.copy(name = name.trim())
        val prior = projects.firstOrNull { it.draft.name == snapshot.name }
        repository.save(prior?.copy(draft = snapshot, engine = "", applicability = "") ?: StoredProject.create(snapshot))
        projects = repository.projects(false)
    }

    fun rename(project: StoredProject, name: String, historical: Boolean) {
        repository.save(project.copy(draft = project.draft.copy(name = name.trim())), historical)
        projects = repository.projects(false)
        history = repository.projects(true)
    }

    fun delete(project: StoredProject, historical: Boolean) {
        repository.delete(project.id, historical)
        projects = repository.projects(false)
        history = repository.projects(true)
    }

    fun begin(value: DesignInput = DesignInput().withUnit(settings.force).withUnit(settings.moment).withUnit(settings.length)) {
        update(value)
        step = 0
        cancelCalculation()
        result = null
        jointResult = null
        failure = null
    }

    fun boltDimensions(d: DesignInput = draft): BoltDimensions? {
        val spec = MetricBolts.sizes[d.bolt]
        val pitch = MetricBolts.pitches(spec).getOrNull(d.joint.pitchIndex) ?: spec.pitch
        return JointInputReader(d).dimensions(BoltDimensions(spec.diameter.toDouble(), pitch))
    }

    fun boltProof(d: DesignInput = draft): Double? {
        val grade = MetricBolts.grades[d.grade]
        return if (!d.joint.customBolt && d.joint.pitchIndex == 0 && d.joint[JointField.BoltMaterial] == grade)
            BoltAllowablePreset.proof(grade,MetricBolts.sizes[d.bolt].diameter) else null
    }

    fun sectionInputs(draft: DesignInput = this.draft): SectionInputs {
        val reader = InputReader(draft)
        val bolt = boltDimensions(draft)
        if (bolt == null) reader.errors["bolt"] = "请补全自定义直径、螺距及来源。"
        val area = if (draft.customArea || draft.threaded) {
            if (draft[Field.Source].isBlank()) reader.errors[Field.Source.name] = "请填写有效剪切面积的依据"
            reader.number(Field.Area, 1e-6, 1e6)
        } else bolt?.shankArea
        val tension = when (draft.tensionAreaMode) {
            TensionAreaMode.Shank -> bolt?.shankArea
            TensionAreaMode.Thread -> bolt?.tensionArea
            TensionAreaMode.Custom -> {
                if (draft[Field.TensionSource].isBlank()) reader.errors[Field.TensionSource.name] = "请填写有效拉伸面积的依据"
                reader.number(Field.TensionArea, 1e-6, 1e6)
            }
        }
        fun allowable(field: Field) = if (draft[field].isBlank()) null
            else reader.number(field, Double.MIN_VALUE, Double.MAX_VALUE)
        val limits = if (draft.joint[JointField.AllowableMode] == "proof") {
            val proof = boltProof(draft)
            val factor = draft.joint[JointField.SafetyFactor].toDoubleOrNull()
            if (proof == null || factor !in BoltAllowablePreset.factors) {
                reader.errors["allowablePreset"] = "请选择适用的碳钢等级、粗牙规格和安全系数，或切换到手动输入。"
                AllowableStresses()
            } else BoltAllowablePreset.estimate(proof,requireNotNull(factor))
        } else AllowableStresses(allowable(Field.Allowable), allowable(Field.AllowableTension), allowable(Field.AllowableEquivalent))
        val customShear = draft.customArea || draft.threaded
        val shearSource = if (customShear) draft[Field.Source] else "公称杆部面积"
        val tensionSource = if (draft.tensionAreaMode == TensionAreaMode.Custom) draft[Field.TensionSource] else draft.tensionAreaMode.label
        val sameSection = if (customShear || draft.tensionAreaMode == TensionAreaMode.Custom) draft.confirmSameSection
            else draft.tensionAreaMode == TensionAreaMode.Shank
        val sections = if (area != null && tension != null)
            SectionProperties(area, tension, sameSection, shearSource, tensionSource) else null
        return SectionInputs(sections, limits, reader.errors)
    }


    fun cancelCalculation() {
        calculationId++
        computation?.cancel()
        computation = null
        busy = false
    }

    fun storeDraft() { repository.saveDraft(draft) }

    fun calculate(automatic: Boolean = false, onComplete: () -> Unit) {
        if (!automatic) {
            debounce?.cancel()
            if (busy) cancelCalculation()
        } else if (busy) return
        result = null
        jointResult = null
        failure = null
        val snapshot = draft
        val layout = geometry(snapshot)
        val load = spatialLoads(snapshot)
        val (sections, allowable, errors) = sectionInputs(snapshot)
        val dimensions = boltDimensions(snapshot)
        val problem = when {
            layout.errors.isNotEmpty() -> 1 to "请修正几何输入"
            errors.isNotEmpty() || sections == null || dimensions == null -> 2 to "请修正螺栓参数"
            load.load == null -> 5 to "请修正载荷输入"
            else -> null
        }
        if (problem != null) {
            if (!automatic) step = problem.first
            failure = problem.second
            return
        }
        busy = true
        val request = ++calculationId
        computation = viewModelScope.launch {
            try {
                val (spatial, comprehensive) = withContext(Dispatchers.Default) {
                    val section = requireNotNull(sections)
                    val result = SpatialBoltGroupCalculator.calculate(layout.points, requireNotNull(load.load), section, allowable)
                    result to DesignCheckEngine.evaluate(
                        JointInputReader(snapshot).design(layout, requireNotNull(dimensions), section, allowable), result)
                }
                result = spatial
                jointResult = comprehensive
                selectedBolt = selectedBolt.coerceIn(1,spatial.bolts.size)
                if (!automatic && spatial.balanced) {
                    repository.save(StoredProject.create(snapshot, comprehensive.status), history = true)
                    history = repository.projects(true)
                }
                if (!automatic) { resultTab = 0; onComplete() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                failure = invalid.message ?: "计算输入无效"
            } catch (invalid: IllegalStateException) {
                failure = invalid.message ?: "计算未完成"
            } finally {
                if (request == calculationId) {
                    busy = false
                    computation = null
                }
            }
        }
    }
}

data class SectionInputs(
    val sections: SectionProperties?, val allowable: AllowableStresses, val errors: Map<String, String>,
)
