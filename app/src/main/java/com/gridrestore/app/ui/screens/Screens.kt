package com.gridrestore.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gridrestore.app.domain.DefaultNavApp
import com.gridrestore.app.domain.EvidenceNotes
import com.gridrestore.app.domain.LatLng
import com.gridrestore.app.domain.NavStatus
import com.gridrestore.app.domain.Stop
import com.gridrestore.app.domain.StopPriority
import com.gridrestore.app.nav.NavHandoff
import com.gridrestore.app.ui.AppViewModel
import com.gridrestore.app.ui.UiState

enum class Tab { Stops, Route, Settings }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    var tab by remember { mutableStateOf(Tab.Stops) }
    val state = vm.state
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("GridRestore 多点线路") },
                actions = {
                    IconButton(onClick = { tab = Tab.Settings }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == Tab.Stops, onClick = { tab = Tab.Stops }, icon = { Text("列表") }, label = { Text("停靠点") })
                NavigationBarItem(selected = tab == Tab.Route, onClick = { tab = Tab.Route }, icon = { Text("路线") }, label = { Text("路线") })
                NavigationBarItem(selected = tab == Tab.Settings, onClick = { tab = Tab.Settings }, icon = { Text("设置") }, label = { Text("设置") })
            }
        },
    ) { pad ->
        Column(modifier = Modifier.padding(pad).fillMaxSize()) {
            state.message?.let { msg ->
                Text(
                    text = msg,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).clickable { vm.clearMessage() },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            when (tab) {
                Tab.Stops -> StopsPane(vm, state)
                Tab.Route -> RoutePane(vm, state)
                Tab.Settings -> SettingsPane(vm, state)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopsPane(vm: AppViewModel, state: UiState) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Stop?>(null) }
    var showBatch by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        val name = uri.lastPathSegment
        context.contentResolver.openInputStream(uri)?.use { vm.importSpreadsheet(it, name) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { editing = vm.newBlankStop() }) {
                Icon(Icons.Default.Add, null); Spacer(modifier = Modifier.width(4.dp)); Text("手动添加")
            }
            OutlinedButton(onClick = { picker.launch(arrayOf("*/*", "text/*", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv")) }) {
                Icon(Icons.Default.UploadFile, null); Spacer(modifier = Modifier.width(4.dp)); Text("导入表格")
            }
            OutlinedButton(onClick = { vm.shareTemplate(false) }) {
                Icon(Icons.Default.Download, null); Spacer(modifier = Modifier.width(4.dp)); Text("模板CSV")
            }
            OutlinedButton(onClick = { vm.shareTemplate(true) }) {
                Icon(Icons.Default.Download, null); Spacer(modifier = Modifier.width(4.dp)); Text("模板XLSX")
            }
            OutlinedButton(onClick = { vm.loadDemo() }) { Text("演示") }
            OutlinedButton(onClick = { vm.selectAll() }) { Text("全选") }
            OutlinedButton(onClick = { showBatch = true }, enabled = state.selectedIds.isNotEmpty()) { Text("批量优先级") }
            if (state.selectedIds.isNotEmpty()) {
                OutlinedButton(onClick = { vm.deleteSelected() }) {
                    Icon(Icons.Default.Delete, null); Spacer(modifier = Modifier.width(4.dp)); Text("删除所选")
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = { vm.optimize(false) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.busy) "规划中…" else "按优先级规划路线")
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text("共 ${state.stops.size} 条 · 已选 ${state.selectedIds.size} · 末栏为优先级", style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(8.dp))

        // header
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(" ", modifier = Modifier.width(40.dp))
            Text("名称 / 地址", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            Text("优先级", modifier = Modifier.width(110.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(modifier = Modifier.height(4.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            itemsIndexed(state.stops, key = { _, s -> s.id }) { _, stop ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = stop.id in state.selectedIds, onCheckedChange = { vm.toggleSelect(stop.id) })
                        Column(modifier = Modifier.weight(1f).clickable { editing = stop }.padding(end = 4.dp)) {
                            Text(stop.name.ifBlank { "(未命名)" }, fontWeight = FontWeight.SemiBold)
                            Text(stop.address, style = MaterialTheme.typography.bodySmall)
                            if (stop.notes.isNotBlank()) Text(stop.notes, style = MaterialTheme.typography.labelSmall)
                        }
                        PriorityDropdown(
                            value = stop.priority,
                            onChange = { vm.setPriority(stop.id, it) },
                        )
                    }
                }
            }
        }
    }

    editing?.let { stop ->
        EditStopDialog(stop = stop, onDismiss = { editing = null }, onSave = { vm.upsertStop(it); editing = null })
    }
    if (showBatch) {
        AlertDialog(
            onDismissRequest = { showBatch = false },
            title = { Text("批量设置优先级") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StopPriority.entries.forEach { p ->
                        Button(onClick = { vm.batchSetPriority(p); showBatch = false }, modifier = Modifier.fillMaxWidth()) {
                            Text(p.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBatch = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun PriorityDropdown(value: StopPriority, onChange: (StopPriority) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = Modifier.width(110.dp)) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(value.label, style = MaterialTheme.typography.labelSmall)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            StopPriority.entries.forEach { p ->
                DropdownMenuItem(text = { Text(p.label) }, onClick = { onChange(p); open = false })
            }
        }
    }
}

@Composable
private fun EditStopDialog(stop: Stop, onDismiss: () -> Unit, onSave: (Stop) -> Unit) {
    var name by remember { mutableStateOf(stop.name) }
    var address by remember { mutableStateOf(stop.address) }
    var lat by remember { mutableStateOf(stop.lat.toString()) }
    var lng by remember { mutableStateOf(stop.lng.toString()) }
    var notes by remember { mutableStateOf(stop.notes) }
    var priority by remember { mutableStateOf(stop.priority) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑停靠点") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(address, { address = it }, label = { Text("地址") }, singleLine = true)
                OutlinedTextField(lat, { lat = it }, label = { Text("纬度") }, singleLine = true)
                OutlinedTextField(lng, { lng = it }, label = { Text("经度") }, singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("备注") })
                Text("优先级")
                StopPriority.entries.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { priority = p }) {
                        Checkbox(checked = priority == p, onCheckedChange = { priority = p })
                        Text(p.label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    stop.copy(
                        name = name.trim(),
                        address = address.trim(),
                        lat = lat.toDoubleOrNull() ?: stop.lat,
                        lng = lng.toDoubleOrNull() ?: stop.lng,
                        notes = notes.trim(),
                        priority = priority,
                    ),
                )
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun RoutePane(vm: AppViewModel, state: UiState) {
    val context = LocalContext.current
    val plan = state.plan
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        if (plan == null) {
            Text("尚未生成路线。在「停靠点」列表规划后，在此逐站导航 / 完成。")
            return
        }
        val mode = when (plan.objective.name) {
            "USER_PRIORITY" -> "优先级加权"
            "GRID_SPEC" -> "电网情景"
            else -> "路程最短"
        }
        Text("模式：$mode · ${plan.legs.size} 站 · ${"%.1f".format(plan.totalKm)} km", fontWeight = FontWeight.SemiBold)
        Text(plan.distanceNote, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = { vm.optimize(remainingOnly = true) }) {
            Icon(Icons.Default.Refresh, null); Spacer(modifier = Modifier.width(4.dp)); Text("重优化剩余")
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            itemsIndexed(plan.legs) { index, leg ->
                val active = index == state.currentLegIndex
                Card(modifier = Modifier.fillMaxWidth().clickable { vm.setCurrentIndex(index) }) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "${leg.stop.plannedSeq ?: (index + 1)}. ${leg.stop.name}",
                            fontWeight = FontWeight.Bold,
                            color = when (leg.stop.navStatus) {
                                NavStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
                                else -> if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(leg.stop.address, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${leg.stop.priority.label} · 行驶 ${"%.1f".format(leg.travelKm)} km / ${"%.0f".format(leg.travelMin)} 分",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        if (active) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val from = if (index == 0) state.origin to state.originName
                                    else {
                                        val prev = plan.legs[index - 1].stop
                                        LatLng(prev.lat, prev.lng) to prev.name
                                    }
                                    NavHandoff.launch(context, state.settings.defaultNavApp, from.first, from.second, leg.stop)
                                }) {
                                    Icon(Icons.Default.Navigation, null); Spacer(modifier = Modifier.width(4.dp)); Text("导航")
                                }
                                OutlinedButton(onClick = { vm.markCurrentCompleted() }) {
                                    Icon(Icons.Default.CheckCircle, null); Spacer(modifier = Modifier.width(4.dp)); Text("完成")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPane(vm: AppViewModel, state: UiState) {
    var key by remember(state.settings.amapWebKey) { mutableStateOf(state.settings.amapWebKey) }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("导航", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DefaultNavApp.entries.forEach { app ->
                val label = when (app) {
                    DefaultNavApp.AMAP -> "高德"
                    DefaultNavApp.BAIDU -> "百度"
                    DefaultNavApp.TENCENT -> "腾讯"
                    DefaultNavApp.SYSTEM -> "系统"
                }
                OutlinedButton(onClick = { vm.updateSettings(state.settings.copy(defaultNavApp = app)) }) {
                    Text(if (state.settings.defaultNavApp == app) "✓ $label" else label)
                }
            }
        }
        SettingSwitch("请求躲避拥堵（需 Key）", "仅矩阵 API 成功时生效", state.settings.avoidCongestion) {
            vm.updateSettings(state.settings.copy(avoidCongestion = it))
        }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("高德 Web Key（可选）") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(onClick = { vm.updateSettings(state.settings.copy(amapWebKey = key.trim())) }) { Text("保存 Key") }
        Text("日常规划与导航交棒不需要 Key。", style = MaterialTheme.typography.bodySmall)

        Spacer(modifier = Modifier.height(8.dp))
        Text("可选：电网情景（默认关闭，不影响主列表）", style = MaterialTheme.typography.titleMedium)
        SettingSwitch("启用电网情景加权", "叠加故障/名录工程参数；主列表仍只显示用户三档优先级", state.settings.enableGridScenario) {
            vm.updateSettings(state.settings.copy(enableGridScenario = it))
        }
        if (state.settings.enableGridScenario) {
            SettingSwitch("故障等级加权", "工程参数", state.settings.enableFaultSeverityWeight) {
                vm.updateSettings(state.settings.copy(enableFaultSeverityWeight = it))
            }
            SettingSwitch("客户优先级（名录）加权", "工程参数；未入名录不计分", state.settings.enableCustomerPriorityWeight) {
                vm.updateSettings(state.settings.copy(enableCustomerPriorityWeight = it))
            }
            Text(EvidenceNotes.LAYER_C, style = MaterialTheme.typography.labelSmall)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("关于", style = MaterialTheme.typography.titleMedium)
        Text(
            "GridRestore 是多点线路规划 App：导入/手填停靠点 → 自选三档优先级 → 加权规划 → 逐站交棒官方导航。与多点优路无隶属关系。未接入任何第三方 AI。",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
