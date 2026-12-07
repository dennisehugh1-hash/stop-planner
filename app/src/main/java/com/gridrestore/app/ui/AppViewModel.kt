package com.gridrestore.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gridrestore.app.data.AmapMatrixClient
import com.gridrestore.app.data.FaultCsvImporter
import com.gridrestore.app.data.PreferencesStore
import com.gridrestore.app.data.SampleData
import com.gridrestore.app.domain.AppSettings
import com.gridrestore.app.domain.LatLng
import com.gridrestore.app.domain.NavStatus
import com.gridrestore.app.domain.RouteOptimizer
import com.gridrestore.app.domain.RoutePlan
import com.gridrestore.app.domain.Stop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.UUID

data class UiState(
    val stops: List<Stop> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val plan: RoutePlan? = null,
    val currentLegIndex: Int = 0,
    val settings: AppSettings = AppSettings(),
    val origin: LatLng = LatLng(30.2741, 120.1551),
    val originName: String = "班组出发点（演示·杭州）",
    val message: String? = null,
    val busy: Boolean = false,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = PreferencesStore(app)
    private val optimizer = RouteOptimizer()

    var state by mutableStateOf(UiState(settings = prefs.load()))
        private set

    init {
        loadDemo()
    }

    fun loadDemo() {
        val stops = SampleData.demoStops()
        state = state.copy(
            stops = stops,
            selectedIds = stops.filter { it.ownershipScope != com.gridrestore.app.domain.OwnershipScope.CUSTOMER_INTERNAL }.map { it.id }.toSet(),
            plan = null,
            currentLegIndex = 0,
            message = "已加载演示故障点（含应排除的用户内部故障）",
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

    fun toggleSelect(id: String) {
        val next = state.selectedIds.toMutableSet()
        if (!next.add(id)) next.remove(id)
        state = state.copy(selectedIds = next)
    }

    fun selectAllRoutable() {
        state = state.copy(
            selectedIds = state.stops
                .filter { it.ownershipScope != com.gridrestore.app.domain.OwnershipScope.CUSTOMER_INTERNAL }
                .map { it.id }.toSet()
        )
    }

    fun updateSettings(s: AppSettings) {
        prefs.save(s)
        state = state.copy(settings = s)
    }

    fun clearMessage() { state = state.copy(message = null) }

    fun importCsv(stream: InputStream) {
        viewModelScope.launch {
            state = state.copy(busy = true)
            val imported = withContext(Dispatchers.IO) { FaultCsvImporter.import(stream) }
            state = state.copy(
                busy = false,
                stops = imported,
                selectedIds = imported.filter { it.ownershipScope != com.gridrestore.app.domain.OwnershipScope.CUSTOMER_INTERNAL }.map { it.id }.toSet(),
                plan = null,
                currentLegIndex = 0,
                message = "已导入 ${imported.size} 条（用户内部故障仍会显示但不参与优化）",
            )
        }
    }

    fun optimize(remainingOnly: Boolean = false) {
        viewModelScope.launch {
            state = state.copy(busy = true, message = null)
            val base = if (remainingOnly && state.plan != null) {
                state.plan!!.legs.filter { it.stop.navStatus != NavStatus.COMPLETED }.map { it.stop }
            } else {
                state.stops.filter { it.id in state.selectedIds }
            }
            if (base.size < 2) {
                state = state.copy(busy = false, message = "请至少选择 2 个可规划停靠点")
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
            state = state.copy(
                busy = false,
                plan = plan,
                currentLegIndex = 0,
                message = "优化完成 · ${plan.legs.size} 站 · ${"%.1f".format(plan.totalKm)} km · ${plan.distanceNote}",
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
            message = "已标记完成：${newLegs[idx].stop.name}",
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
    )
}
