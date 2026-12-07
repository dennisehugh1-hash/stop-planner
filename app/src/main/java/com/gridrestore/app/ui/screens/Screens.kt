package com.gridrestore.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import com.gridrestore.app.domain.OwnershipScope
import com.gridrestore.app.domain.Stop
import com.gridrestore.app.nav.NavHandoff
import com.gridrestore.app.ui.AppViewModel
import com.gridrestore.app.ui.UiState

enum class Tab { Stops, Route, Settings }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    var tab by remember { mutableStateOf(Tab.Stops) }
    val state = vm.state
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("GridRestore 抢修路径") },
                actions = {
                    IconButton(onClick = { tab = Tab.Settings }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == Tab.Stops,
                    onClick = { tab = Tab.Stops },
                    icon = { Text("地点") },
                    label = { Text("地点") },
                )
                NavigationBarItem(
                    selected = tab == Tab.Route,
                    onClick = { tab = Tab.Route },
                    icon = { Text("路线") },
                    label = { Text("路线") },
                )
                NavigationBarItem(
                    selected = tab == Tab.Settings,
                    onClick = { tab = Tab.Settings },
                    icon = { Text("设置") },
                    label = { Text("设置") },
                )
            }
        },
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize(),
        ) {
            state.message?.let { msg ->
                Text(
                    text = msg,
                    modifier = Modifier
                        .padding(12.dp)
                        .clickable { vm.clearMessage() },
                    color = MaterialTheme.colorScheme.primary,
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

@Composable
private fun StopsPane(vm: AppViewModel, state: UiState) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Stop?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openInputStream(uri)?.use { vm.importCsv(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.selectAllRoutable() }) { Text("全选可规划") }
            OutlinedButton(onClick = { picker.launch("*/*") }) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("导入CSV")
            }
            OutlinedButton(onClick = { vm.loadDemo() }) { Text("演示数据") }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { vm.optimize(false) },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.busy) "优化中…" else "一键优化停靠顺序")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "已选 ${state.selectedIds.size} / ${state.stops.size}（用户内部故障不参与优化）",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { editing = vm.newBlankStop() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("添加停靠点")
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(state.stops, key = { _, s -> s.id }) { _, stop ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = stop.id in state.selectedIds,
                            onCheckedChange = { vm.toggleSelect(stop.id) },
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editing = stop },
                        ) {
                            Text(stop.name.ifBlank { "(未命名)" }, fontWeight = FontWeight.SemiBold)
                            Text(stop.address, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "${"%.5f".format(stop.lat)}, ${"%.5f".format(stop.lng)} · ${stop.navStatus}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            if (stop.ownershipScope == OwnershipScope.CUSTOMER_INTERNAL) {
                                Text(
                                    text = "用户内部故障 · 不进入路径优化",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        IconButton(onClick = { vm.deleteStop(stop.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除")
                        }
                    }
                }
            }
        }
    }

    editing?.let { stop ->
        EditStopDialog(
            stop = stop,
            onDismiss = { editing = null },
            onSave = {
                vm.upsertStop(it)
                editing = null
            },
        )
    }
}

@Composable
private fun EditStopDialog(stop: Stop, onDismiss: () -> Unit, onSave: (Stop) -> Unit) {
    var name by remember { mutableStateOf(stop.name) }
    var address by remember { mutableStateOf(stop.address) }
    var lat by remember { mutableStateOf(stop.lat.toString()) }
    var lng by remember { mutableStateOf(stop.lng.toString()) }
    var notes by remember { mutableStateOf(stop.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑停靠点") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("地址") }, singleLine = true)
                OutlinedTextField(value = lat, onValueChange = { lat = it }, label = { Text("纬度") }, singleLine = true)
                OutlinedTextField(value = lng, onValueChange = { lng = it }, label = { Text("经度") }, singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("备注") })
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        stop.copy(
                            name = name.trim(),
                            address = address.trim(),
                            lat = lat.toDoubleOrNull() ?: stop.lat,
                            lng = lng.toDoubleOrNull() ?: stop.lng,
                            notes = notes.trim(),
                        ),
                    )
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun RoutePane(vm: AppViewModel, state: UiState) {
    val context = LocalContext.current
    val plan = state.plan
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        if (plan == null) {
            Text("尚未生成路线。请在「地点」页选择停靠点并优化。")
            return
        }
        Text(
            text = "目标：${if (plan.objective.name.contains("SPEC")) "加权到达罚分（工程参数）" else "路程最短"} · 违约预估 ${plan.breaches} 站",
            fontWeight = FontWeight.SemiBold,
        )
        Text(plan.distanceNote, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = { vm.optimize(remainingOnly = true) }) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("重优化剩余")
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(plan.legs) { index, leg ->
                val active = index == state.currentLegIndex
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.setCurrentIndex(index) },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "${leg.stop.plannedSeq ?: (index + 1)}. ${leg.stop.name}",
                            fontWeight = FontWeight.Bold,
                            color = when (leg.stop.navStatus) {
                                NavStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
                                else -> if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            },
                        )
                        Text(leg.stop.address, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "行驶 ${"%.1f".format(leg.travelKm)} km / ${"%.0f".format(leg.travelMin)} 分 · 到达累计 ${"%.0f".format(leg.arriveMin)} 分 · SLA ${leg.slaMin} 分 · P=${"%.0f".format(leg.priority)}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        if (leg.breached) {
                            Text("预计超到达时限", color = MaterialTheme.colorScheme.error)
                        }
                        if (active) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val from = if (index == 0) {
                                            state.origin to state.originName
                                        } else {
                                            val prev = plan.legs[index - 1].stop
                                            LatLng(prev.lat, prev.lng) to prev.name
                                        }
                                        NavHandoff.launch(
                                            context,
                                            state.settings.defaultNavApp,
                                            from.first,
                                            from.second,
                                            leg.stop,
                                        )
                                    },
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("导航")
                                }
                                OutlinedButton(onClick = { vm.markCurrentCompleted() }) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("完成")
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("加权线路优化（默认关闭）", style = MaterialTheme.typography.titleMedium)
        SettingSwitch(
            title = "故障等级加权",
            subtitle = "紧急度 E + SLA 迫近 T + 事故附加 A_acc（工程参数）。时限数字仍用国标 45/90/120。",
            checked = state.settings.enableFaultSeverityWeight,
            onChange = { vm.updateSettings(state.settings.copy(enableFaultSeverityWeight = it)) },
        )
        SettingSwitch(
            title = "客户优先级加权",
            subtitle = "仅当 in_official_list=true 时使用名录等级 U；医院等次不自动套一级。",
            checked = state.settings.enableCustomerPriorityWeight,
            onChange = { vm.updateSettings(state.settings.copy(enableCustomerPriorityWeight = it)) },
        )

        Text("导航与地图", style = MaterialTheme.typography.titleMedium)
        Text("默认导航 App")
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
        SettingSwitch(
            title = "请求躲避拥堵（矩阵 API）",
            subtitle = "仅在已配置高德 Web Key 且矩阵调用成功时生效。",
            checked = state.settings.avoidCongestion,
            onChange = { vm.updateSettings(state.settings.copy(avoidCongestion = it)) },
        )

        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("高德 Web 服务 Key（可选，勿提交到 Git）") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(onClick = { vm.updateSettings(state.settings.copy(amapWebKey = key.trim())) }) {
            Text("保存 Key 到本机")
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("关于与依据分层", style = MaterialTheme.typography.titleMedium)
        Text(EvidenceNotes.LAYER_A)
        Text(EvidenceNotes.LAYER_B)
        Text(EvidenceNotes.LAYER_C)
        Text(
            text = "GridRestore 是原创电网抢修多点路径优化 App，交互对齐「多点优化后逐站交棒导航」模式，与多点优路 / youlumap.com 无隶属关系。",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
