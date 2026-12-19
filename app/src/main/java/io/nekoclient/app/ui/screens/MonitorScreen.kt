package io.nekoclient.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.nekoclient.app.logs.LogEntry
import io.nekoclient.app.logs.LogLevel
import io.nekoclient.app.model.SessionRecord
import io.nekoclient.app.model.TrafficSnapshot
import io.nekoclient.app.ui.components.*
import io.nekoclient.app.ui.theme.LocalNekoStrings
import io.nekoclient.app.utils.Formatters
import io.nekoclient.app.vpn.VpnStatusInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MonitorScreen(
    vpnStatus: VpnStatusInfo,
    traffic: TrafficSnapshot,
    history: List<SessionRecord>,
    logs: List<LogEntry>,
    onClearHistory: () -> Unit,
    onClearLogs: () -> Unit,
    onCopyLogs: () -> Unit,
    onExportLogs: () -> Unit,
    onExportDiagnostics: () -> Unit
) {
    val s = LocalNekoStrings.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Stats, 1 = Logs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp)
    ) {
        Text(s.navMonitor, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(10.dp))

        NekoSegmentedRow(
            options = listOf(
                s.statsTab to (activeTab == 0),
                "${s.logsTab} (${logs.size})" to (activeTab == 1)
            ),
            onSelect = { activeTab = it }
        )

        Spacer(Modifier.height(12.dp))

        if (activeTab == 0) {
            StatisticsTabContent(
                vpnStatus = vpnStatus,
                traffic = traffic,
                history = history,
                onClearHistory = onClearHistory
            )
        } else {
            LogsTabContent(
                logs = logs,
                onClearLogs = onClearLogs,
                onCopyLogs = onCopyLogs,
                onExportLogs = onExportLogs,
                onExportDiagnostics = onExportDiagnostics
            )
        }
    }
}

@Composable
private fun StatisticsTabContent(
    vpnStatus: VpnStatusInfo,
    traffic: TrafficSnapshot,
    history: List<SessionRecord>,
    onClearHistory: () -> Unit
) {
    val s = LocalNekoStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        item {
            NekoCard(modifier = Modifier.fillMaxWidth(), useAgslRefraction = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Live Throughput", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${vpnStatus.activeProfile?.name ?: "Idle"} · ${vpnStatus.activeCore.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = Formatters.formatDuration(traffic.sessionDurationSec),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                Spacer(Modifier.height(14.dp))

                MonochromeSpeedChart(
                    downloadSeries = traffic.downloadHistory,
                    uploadSeries = traffic.uploadHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                )

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatCell(label = "↓ ${s.download}", value = Formatters.formatSpeed(traffic.downloadSpeedBps), sub = Formatters.formatBytes(traffic.sessionRxBytes))
                    StatCell(label = "↑ ${s.upload}", value = Formatters.formatSpeed(traffic.uploadSpeedBps), sub = Formatters.formatBytes(traffic.sessionTxBytes))
                    StatCell(label = s.totalTraffic, value = Formatters.formatBytes(traffic.sessionRxBytes + traffic.sessionTxBytes), sub = vpnStatus.state.name)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NekoSectionTitle(s.sessionHistory)
                if (history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text(s.clearLogs)
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                NekoCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = s.noHistory,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(history, key = { it.id }) { rec ->
                val durSec = ((rec.endedAt - rec.startedAt) / 1000L).coerceAtLeast(0L)
                NekoCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.profileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${Formatters.formatDateTime(rec.startedAt)} · ${Formatters.formatDuration(durSec)} · ${rec.coreType.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatBytes(rec.rxBytes + rec.txBytes),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace)
                            )
                            Text(
                                text = "↓${Formatters.formatBytes(rec.rxBytes)} ↑${Formatters.formatBytes(rec.txBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonochromeSpeedChart(
    downloadSeries: List<Long>,
    uploadSeries: List<Long>,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val uploadColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Subtle horizontal grid lines
        for (i in 0..3) {
            val y = h * (i / 3f)
            drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }

        val maxVal = maxOf(
            downloadSeries.maxOrNull() ?: 0L,
            uploadSeries.maxOrNull() ?: 0L,
            1024L
        ).toFloat()

        fun drawSmoothSeries(series: List<Long>, color: Color, fillArea: Boolean, dashed: Boolean) {
            if (series.size < 2) return
            val stepX = w / (series.size - 1).coerceAtLeast(1)
            val points = series.mapIndexed { idx, v ->
                val x = idx * stepX
                val y = h - (v.toFloat() / maxVal).coerceIn(0f, 1f) * (h * 0.88f) - h * 0.04f
                Offset(x, y)
            }

            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val midX = (p0.x + p1.x) / 2f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }

            if (fillArea) {
                val fillPath = Path().apply {
                    addPath(path)
                    lineTo(points.last().x, h)
                    lineTo(points.first().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = 0.24f), Color.Transparent)
                    )
                )
            }

            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = if (dashed) 2.5f else 4f,
                    cap = StrokeCap.Round,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null
                )
            )
        }

        drawSmoothSeries(uploadSeries, uploadColor, fillArea = false, dashed = true)
        drawSmoothSeries(downloadSeries, lineColor, fillArea = true, dashed = false)
    }
}

@Composable
private fun StatCell(label: String, value: String, sub: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"))
        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LogsTabContent(
    logs: List<LogEntry>,
    onClearLogs: () -> Unit,
    onCopyLogs: () -> Unit,
    onExportLogs: () -> Unit,
    onExportDiagnostics: () -> Unit
) {
    val s = LocalNekoStrings.current
    var query by remember { mutableStateOf("") }
    var filterLevel by remember { mutableStateOf<LogLevel?>(null) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    val visibleLogs = remember(logs, query, filterLevel) {
        logs.asReversed().filter { entry ->
            (filterLevel == null || entry.level == filterLevel) &&
                (query.isBlank() || entry.message.contains(query, true) || entry.source.contains(query, true))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(s.searchLogs, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = filterLevel == null, onClick = { filterLevel = null }, label = { Text("ALL") })
            LogLevel.entries.forEach { lvl ->
                FilterChip(
                    selected = filterLevel == lvl,
                    onClick = { filterLevel = if (filterLevel == lvl) null else lvl },
                    label = { Text(lvl.tag) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = onCopyLogs, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.copyLogs, style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(onClick = onExportLogs, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Icon(Icons.Rounded.SaveAlt, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.exportLogs, style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(onClick = onExportDiagnostics, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Icon(Icons.Rounded.BugReport, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Diag", style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClearLogs) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = s.clearLogs)
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 112.dp)
        ) {
            items(visibleLogs, key = { it.id }) { entry ->
                val ts = remember(entry.timestamp) { fmt.format(Date(entry.timestamp)) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$ts [${entry.level.tag}]",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (entry.level == LogLevel.ERROR) FontWeight.Bold else FontWeight.Normal,
                        color = if (entry.level == LogLevel.ERROR) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${entry.source}: ${entry.message}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
