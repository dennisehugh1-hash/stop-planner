package com.gridrestore.app.ui

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gridrestore.app.data.AmapMatrixClient
import com.gridrestore.app.data.PreferencesStore
import com.gridrestore.app.data.SampleData
import com.gridrestore.app.data.SpreadsheetIO
import com.gridrestore.app.domain.AppSettings
import com.gridrestore.app.domain.LatLng
import com.gridrestore.app.domain.NavStatus
import com.gridrestore.app.domain.RouteOptimizer
import com.gridrestore.app.domain.RoutePlan
import com.gridrestore.app.domain.Stop
import com.gridrestore.app.domain.StopPriority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.UUID

data class UiState(
    val stops: List<Stop> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val plan: RoutePlan? = null,
    val currentLegIndex: Int = 0,
    val settings: AppSettings = AppSettings(),
    val origin: LatLng = LatLng(30.2741, 120.1551),
    val originName: String = "出发点",
    val message: String? = null,
    val busy: Boolean = false,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = PreferencesStore(app)
    private val optimizer = RouteOptimizer()

    var state by mutableStateOf(UiState(settings = prefs.load()))
        private set

    init {
        // 空列表起步；可点「演示数据」
        state = state.copy(stops = emptyList())
    }

    fun loadDemo() {
        val stops = SampleData.demoStops()
        state = state.copy(
            stops = stops,
            selectedIds = stops.map { it.id }.toSet(),
            plan = null,
            currentLegIndex = 0,
            message = "已加载演示停靠点",
        )
    }

    fun upsertStop(stop: Stop) {
        val list = state.stops.toMutableList()
        val i = list.indexOfFirst { it.id == stop.id }
        if (i >= 0) list[i] = stop else list.add(stop)
        state = state.copy(stops = list, plan = null)
    }

    fun deleteStop(id: String) {
        state = state.copy(
            stops = state.stops.filterNot { it.id == id },
            selectedIds = state.selectedIds - id,
            plan = null,
        )
    }

    fun deleteSelected() {
        val ids = state.selectedIds
        state = state.copy(
            stops = state.stops.filterNot { it.id in ids },
            selectedIds = emptySet(),
            plan = null,
            message = "已删除 ${ids.size} 条",
        )
    }

    fun toggleSelect(id: String) {
        val next = state.selectedIds.toMutableSet()
        if (!next.add(id)) next.remove(id)
        state = state.copy(selectedIds = next)
    }

    fun selectAll() {
        state = state.copy(selectedIds = state.stops.map { it.id }.toSet())
    }

    fun clearSelection() {
        state = state.copy(selectedIds = emptySet())
    }

    fun setPriority(id: String, priority: StopPriority) {
        state = state.copy(
            stops = state.stops.map { if (it.id == id) it.copy(priority = priority) else it },
            plan = null,
        )
    }

    fun batchSetPriority(priority: StopPriority) {
        val ids = state.selectedIds
        if (ids.isEmpty()) {
            state = state.copy(message = "请先勾选要改优先级的行")
            return
        }
        state = state.copy(
            stops = state.stops.map { if (it.id in ids) it.copy(priority = priority) else it },
            plan = null,
            message = "已将 ${ids.size} 条设为「${priority.label}」",
        )
    }

    fun updateSettings(s: AppSettings) {
        prefs.save(s)
        state = state.copy(settings = s)
    }

    fun clearMessage() { state = state.copy(message = null) }

    /** 导入并合并到当前统一列表。 */
    fun importSpreadsheet(stream: InputStream, fileName: String? = null) {
        viewModelScope.launch {
            state = state.copy(busy = true)
            val result = withContext(Dispatchers.IO) { SpreadsheetIO.import(stream, fileName) }
            val merged = state.stops + result.stops
            val msg = buildString {
                append("导入 ${result.stops.size} 条，已合并到同一列表（共 ${merged.size}）")
                if (result.skipped > 0) append("，跳过 ${result.skipped} 行")
                if (result.messages.isNotEmpty()) append("。").append(result.messages.take(3).joinToString("；"))
            }
            state = state.copy(
                busy = false,
                stops = merged,
                selectedIds = state.selectedIds + result.stops.map { it.id },
                plan = null,
                currentLegIndex = 0,
                message = msg,
            )
        }
    }

    fun shareTemplate(asXlsx: Boolean) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val bytes = withContext(Dispatchers.IO) {
                if (asXlsx) SpreadsheetIO.templateXlsxBytes() else SpreadsheetIO.templateCsvBytes()
            }
            val name = if (asXlsx) "GridRestore-停靠点模板.xlsx" else "GridRestore-停靠点模板.csv"
            val file = File(app.cacheDir, name)
            withContext(Dispatchers.IO) { file.writeBytes(bytes) }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = if (asXlsx) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" else "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "分享导入模板").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(chooser)
        }
    }

    fun optimize(remainingOnly: Boolean = false) {
        viewModelScope.launch {
            state = state.copy(busy = true, message = null)
            val base = if (remainingOnly && state.plan != null) {
                state.plan!!.legs.filter { it.stop.navStatus != NavStatus.COMPLETED }.map { it.stop }
            } else {
                val selected = state.stops.filter { it.id in state.selectedIds }
                if (selected.isNotEmpty()) selected else state.stops
            }
            if (base.size < 2) {
                state = state.copy(busy = false, message = "请至少准备 2 个停靠点再规划")
                return@launch
            }
            val matrix = AmapMatrixClient.drivingDurationMatrixMin(
                key = state.settings.amapWebKey,
                origin = state.origin,
                stops = base,
                avoidCongestion = state.settings.avoidCongestion,
            )
            val plan = withContext(Dispatchers.Default) {
                optimizer.optimize(
                    origin = state.origin,
                    stops = base,
                    settings = state.settings,
                    nowEpochMs = System.currentTimeMillis(),
                    durationMatrixMin = matrix,
                )
            }
            val mode = when (plan.objective) {
                com.gridrestore.app.domain.OptimizeObjective.DISTANCE -> "路程最短"
                com.gridrestore.app.domain.OptimizeObjective.USER_PRIORITY -> "优先级加权（工程参数）"
                com.gridrestore.app.domain.OptimizeObjective.GRID_SPEC -> "电网情景加权（工程参数）"
            }
            state = state.copy(
                busy = false,
                plan = plan,
                currentLegIndex = 0,
                message = "规划完成 · $mode · ${plan.legs.size} 站 · ${"%.1f".format(plan.totalKm)} km",
            )
        }
    }

    fun markCurrentCompleted() {
        val plan = state.plan ?: return
        val idx = state.currentLegIndex
        if (idx !in plan.legs.indices) return
        val newLegs = plan.legs.mapIndexed { i, leg ->
            if (i == idx) leg.copy(stop = leg.stop.copy(navStatus = NavStatus.COMPLETED)) else leg
        }
        val nextIndex = if (idx < newLegs.lastIndex) idx + 1 else idx
        val id = newLegs[idx].stop.id
        state = state.copy(
            plan = plan.copy(legs = newLegs),
            currentLegIndex = nextIndex,
            stops = state.stops.map { if (it.id == id) it.copy(navStatus = NavStatus.COMPLETED) else it },
            message = "已完成：${newLegs[idx].stop.name}",
        )
    }

    fun setCurrentIndex(i: Int) {
        state = state.copy(currentLegIndex = i.coerceIn(0, (state.plan?.legs?.lastIndex ?: 0)))
    }

    fun newBlankStop(): Stop = Stop(
        id = UUID.randomUUID().toString(),
        name = "",
        address = "",
        lat = state.origin.lat,
        lng = state.origin.lng,
        priority = StopPriority.NORMAL,
    )
}
