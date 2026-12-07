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
import kotlinx.coroutines.flow.collect
import com.chenyun.boltgroupdesigner.data.repository.ProjectRepository
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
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

    fun update(value: DesignInput) {
        if (value == draft) return
        draft = value
        repository.saveDraft(value)
        result = null
        failure = null
    }

    fun changeUnit(unit: Units) {
        val value = draft.withUnit(unit)
        if (value == draft) return
        draft = value
        repository.saveDraft(value)
    }

    fun defaultUnit(unit: Units) { viewModelScope.launch { settingsStore.setUnit(unit) } }
    fun precision(value: Int) { viewModelScope.launch { settingsStore.setPrecision(value) } }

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
        result = null
        failure = null
    }

    fun sectionInputs(): SectionInputs {
        val reader = InputReader(draft)
        val bolt = MetricBolts.sizes[draft.bolt]
        val area = if (draft.customArea || draft.threaded) {
            if (draft[Field.Source].isBlank()) reader.errors[Field.Source.name] = "请填写有效剪切面积的依据"
            reader.number(Field.Area, 1e-6, 1e6)
        } else bolt.shankArea
        val tension = when (draft.tensionAreaMode) {
            TensionAreaMode.Shank -> bolt.shankArea
            TensionAreaMode.Thread -> bolt.tensileArea
            TensionAreaMode.Custom -> {
                if (draft[Field.TensionSource].isBlank()) reader.errors[Field.TensionSource.name] = "请填写有效拉伸面积的依据"
                reader.number(Field.TensionArea, 1e-6, 1e6)
            }
        }
        fun allowable(field: Field) = if (draft[field].isBlank()) null
            else reader.number(field, Double.MIN_VALUE, Double.MAX_VALUE)
        val limits = AllowableStresses(allowable(Field.Allowable), allowable(Field.AllowableTension), allowable(Field.AllowableEquivalent))
        val customShear = draft.customArea || draft.threaded
        val shearSource = if (customShear) draft[Field.Source] else "公称杆部面积 πd²/4"
        val tensionSource = if (draft.tensionAreaMode == TensionAreaMode.Custom) draft[Field.TensionSource] else draft.tensionAreaMode.label
        val sameSection = if (customShear || draft.tensionAreaMode == TensionAreaMode.Custom) draft.confirmSameSection
            else draft.tensionAreaMode == TensionAreaMode.Shank
        val sections = if (area != null && tension != null)
            SectionProperties(area, tension, sameSection, shearSource, tensionSource) else null
        return SectionInputs(sections, limits, reader.errors)
    }


    fun calculate(): Boolean {
        result = null
        val layout = geometry(draft)
        val load = spatialLoads(draft)
        val (sections, allowable, errors) = sectionInputs()
        val problem = when {
            draft.connection == Connection.Friction -> 0 to "预紧摩擦型连接分析将在后续版本提供"
            layout.errors.isNotEmpty() -> 1 to "请修正几何输入"
            errors.isNotEmpty() || sections == null -> 2 to "请修正螺栓参数"
            load.load == null -> 3 to "请修正载荷输入"
            else -> null
        }
        if (problem != null) {
            step = problem.first
            failure = problem.second
            return false
        }
        return runCatching {
            val calculated = SpatialBoltGroupCalculator.calculate(layout.points, requireNotNull(load.load), requireNotNull(sections), allowable)
            result = calculated
            if (calculated.balanced) {
                repository.save(StoredProject.create(draft, calculated.status), history = true)
                history = repository.projects(true)
            }
            resultTab = 0
            failure = null
            true
        }.getOrElse {
            failure = it.message ?: "计算失败"
            false
        }
    }
}

data class SectionInputs(
    val sections: SectionProperties?, val allowable: AllowableStresses, val errors: Map<String, String>,
)
