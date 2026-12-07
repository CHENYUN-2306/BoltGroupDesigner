package com.chenyun.boltgroupdesigner.ui.design

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.chenyun.boltgroupdesigner.data.repository.ProjectRepository
import com.chenyun.boltgroupdesigner.data.standards.MetricBolts
import com.chenyun.boltgroupdesigner.domain.calculation.BoltGroupCalculator
import com.chenyun.boltgroupdesigner.domain.calculation.GroupResult
import com.chenyun.boltgroupdesigner.domain.model.Connection
import com.chenyun.boltgroupdesigner.domain.model.Units
import com.chenyun.boltgroupdesigner.domain.validation.*

class DesignViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(application)
    var draft by mutableStateOf(repository.loadDraft())
        private set
    var step by mutableStateOf(0)
    var result by mutableStateOf<GroupResult?>(null)
        private set
    var failure by mutableStateOf<String?>(null)
        private set
    var history by mutableStateOf(repository.history())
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

    fun begin(value: DesignInput = DesignInput()) {
        update(value)
        step = 0
        result = null
        failure = null
    }

    fun shearInputs(): Triple<Double?, Double?, Map<String, String>> {
        val reader = InputReader(draft)
        val bolt = MetricBolts.sizes[draft.bolt]
        val area = if (draft.customArea || draft.threaded) {
            if (draft[Field.Source].isBlank()) reader.errors[Field.Source.name] = "请填写有效剪切面积的依据"
            reader.number(Field.Area, 1e-6, 1e6)
        } else bolt.shankArea
        val allowable = if (draft[Field.Allowable].isBlank()) null
            else reader.number(Field.Allowable, 1e-6, 1e6)
        return Triple(area, allowable, reader.errors)
    }

    fun calculate(): Boolean {
        result = null
        val layout = geometry(draft)
        val load = loads(draft)
        val (area, allowable, errors) = shearInputs()
        val problem = when {
            draft.connection != Connection.Bearing -> 0 to "当前版本仅支持普通承压型连接"
            layout.errors.isNotEmpty() -> 1 to "请修正几何输入"
            errors.isNotEmpty() || area == null -> 2 to "请修正螺栓参数"
            load.loads == null -> 3 to "请修正载荷输入"
            else -> null
        }
        if (problem != null) {
            step = problem.first
            failure = problem.second
            return false
        }
        return runCatching {
            result = BoltGroupCalculator.calculate(layout.points, requireNotNull(load.loads), requireNotNull(area), allowable)
            repository.remember(draft)
            history = repository.history()
            resultTab = 0
            failure = null
            true
        }.getOrElse {
            failure = it.message ?: "计算失败"
            false
        }
    }
}
