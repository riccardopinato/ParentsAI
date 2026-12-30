package com.example.ui

import android.content.Context
import com.example.DiaryWeekReport
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.*
import com.example.ui.theme.*
import com.example.viewmodel.BabyViewModel
import com.example.viewmodel.MilestoneWriteState
import com.example.service.PhotoAlbumStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

// ==========================================
// WHO Percentile Standards Data Service
// ==========================================
data class WhoDataPoint(val month: Int, val p3: Float, val p50: Float, val p97: Float)

object WhoDataService {
    val weightMale = listOf(
        WhoDataPoint(0, 2.5f, 3.3f, 4.2f),
        WhoDataPoint(1, 3.2f, 4.5f, 5.7f),
        WhoDataPoint(2, 4.0f, 5.6f, 7.0f),
        WhoDataPoint(3, 4.7f, 6.4f, 8.0f),
        WhoDataPoint(4, 5.3f, 7.0f, 8.7f),
        WhoDataPoint(5, 5.8f, 7.5f, 9.3f),
        WhoDataPoint(6, 6.2f, 7.9f, 9.8f),
        WhoDataPoint(7, 6.5f, 8.3f, 10.3f),
        WhoDataPoint(8, 6.9f, 8.6f, 10.7f),
        WhoDataPoint(9, 7.1f, 8.9f, 11.0f),
        WhoDataPoint(10, 7.4f, 9.2f, 11.4f),
        WhoDataPoint(11, 7.6f, 9.4f, 11.7f),
        WhoDataPoint(12, 7.8f, 9.6f, 12.0f)
    )

    val heightMale = listOf(
        WhoDataPoint(0, 46.1f, 49.9f, 53.7f),
        WhoDataPoint(1, 50.8f, 54.7f, 58.6f),
        WhoDataPoint(2, 54.4f, 58.4f, 62.4f),
        WhoDataPoint(3, 57.3f, 61.4f, 65.5f),
        WhoDataPoint(4, 59.7f, 63.9f, 68.0f),
        WhoDataPoint(5, 61.7f, 65.9f, 70.1f),
        WhoDataPoint(6, 63.3f, 67.6f, 71.9f),
        WhoDataPoint(7, 64.8f, 69.2f, 73.5f),
        WhoDataPoint(8, 66.2f, 70.6f, 75.0f),
        WhoDataPoint(9, 67.5f, 72.0f, 76.5f),
        WhoDataPoint(10, 68.7f, 73.3f, 77.9f),
        WhoDataPoint(11, 69.9f, 74.5f, 79.2f),
        WhoDataPoint(12, 71.0f, 75.7f, 80.5f)
    )

    val headMale = listOf(
        WhoDataPoint(0, 32.1f, 34.5f, 36.9f),
        WhoDataPoint(1, 35.1f, 37.3f, 39.5f),
        WhoDataPoint(2, 36.9f, 39.1f, 41.3f),
        WhoDataPoint(3, 38.3f, 40.5f, 42.7f),
        WhoDataPoint(4, 39.4f, 41.6f, 43.8f),
        WhoDataPoint(5, 40.3f, 42.6f, 44.8f),
        WhoDataPoint(6, 41.1f, 43.3f, 45.6f),
        WhoDataPoint(7, 41.8f, 44.0f, 46.3f),
        WhoDataPoint(8, 42.4f, 44.5f, 46.9f),
        WhoDataPoint(9, 42.9f, 45.0f, 47.4f),
        WhoDataPoint(10, 43.3f, 45.4f, 47.8f),
        WhoDataPoint(11, 43.7f, 45.8f, 48.2f),
        WhoDataPoint(12, 44.0f, 46.1f, 48.5f)
    )

    val weightFemale = listOf(
        WhoDataPoint(0, 2.4f, 3.2f, 4.2f),
        WhoDataPoint(1, 3.0f, 4.0f, 5.5f),
        WhoDataPoint(2, 3.7f, 4.7f, 6.6f),
        WhoDataPoint(3, 4.2f, 5.4f, 7.5f),
        WhoDataPoint(4, 4.8f, 6.0f, 8.2f),
        WhoDataPoint(5, 5.3f, 6.7f, 8.8f),
        WhoDataPoint(6, 5.7f, 7.3f, 9.3f),
        WhoDataPoint(7, 6.1f, 7.9f, 9.8f),
        WhoDataPoint(8, 6.4f, 8.4f, 10.2f),
        WhoDataPoint(9, 6.6f, 8.9f, 10.5f),
        WhoDataPoint(10, 6.9f, 9.3f, 10.9f),
        WhoDataPoint(11, 7.1f, 9.7f, 11.2f),
        WhoDataPoint(12, 7.3f, 10.0f, 11.5f)
    )

    val heightFemale = listOf(
        WhoDataPoint(0, 45.4f, 49.1f, 52.9f),
        WhoDataPoint(1, 49.8f, 53.7f, 57.6f),
        WhoDataPoint(2, 53.0f, 57.1f, 61.1f),
        WhoDataPoint(3, 55.6f, 59.8f, 64.0f),
        WhoDataPoint(4, 57.8f, 62.1f, 66.4f),
        WhoDataPoint(5, 59.6f, 64.0f, 68.5f),
        WhoDataPoint(6, 61.2f, 65.7f, 70.3f),
        WhoDataPoint(7, 62.7f, 67.3f, 71.9f),
        WhoDataPoint(8, 64.0f, 68.7f, 73.5f),
        WhoDataPoint(9, 65.3f, 70.1f, 75.0f),
        WhoDataPoint(10, 66.5f, 71.5f, 76.4f),
        WhoDataPoint(11, 67.7f, 72.8f, 77.8f),
        WhoDataPoint(12, 68.9f, 74.0f, 79.2f)
    )

    val headFemale = listOf(
        WhoDataPoint(0, 31.7f, 33.9f, 36.1f),
        WhoDataPoint(1, 34.3f, 36.5f, 38.7f),
        WhoDataPoint(2, 35.8f, 38.0f, 40.3f),
        WhoDataPoint(3, 37.1f, 39.3f, 41.5f),
        WhoDataPoint(4, 38.1f, 40.3f, 42.6f),
        WhoDataPoint(5, 38.9f, 41.2f, 43.4f),
        WhoDataPoint(6, 39.6f, 41.9f, 44.2f),
        WhoDataPoint(7, 40.2f, 42.5f, 44.8f),
        WhoDataPoint(8, 40.7f, 43.1f, 45.4f),
        WhoDataPoint(9, 41.2f, 43.6f, 45.9f),
        WhoDataPoint(10, 41.6f, 44.0f, 46.3f),
        WhoDataPoint(11, 42.0f, 44.4f, 46.7f),
        WhoDataPoint(12, 42.3f, 44.7f, 47.0f)
    )
}

// A missing or historical simulated photo must never masquerade as an actual child.
@Composable
internal fun DiaryPhoto(key: String, description: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = PhotoAlbumStorage.existingPhoto(File(context.filesDir, "photos"), key)
    if (file != null) {
        AsyncImage(model = file, contentDescription = description, modifier = modifier,
            contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Default.BrokenImage, contentDescription = "Foto non disponibile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ==========================================
// 1. GROWTH RECORD SCREEN WITH WHO PERCENTILES
// ==========================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrowthScreen(
    profile: BabyProfile?,
    records: List<GrowthRecord>,
    onBackClick: () -> Unit,
    onAddRecord: (timestamp: Long, weight: Double, height: Double, head: Double, note: String?) -> Unit,
    onDeleteRecord: suspend (GrowthRecord) -> Boolean
) {
    var selectedChart by remember { mutableStateOf(ChartType.WEIGHT) }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDeletion by remember { mutableStateOf<GrowthRecord?>(null) }

    val measuredRecords = growthSeries(records, selectedChart)
    val birthDate = profile?.birthDateTimestamp ?: System.currentTimeMillis()
    val isMale = profile?.isMale ?: true
    val whoList = when (selectedChart) {
        ChartType.WEIGHT -> if (isMale) WhoDataService.weightMale else WhoDataService.weightFemale
        ChartType.HEIGHT -> if (isMale) WhoDataService.heightMale else WhoDataService.heightFemale
        ChartType.HEAD -> if (isMale) WhoDataService.headMale else WhoDataService.headFemale
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Grafici di Crescita 📈", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Indietro")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_growth_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Aggiungi Misura")
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .testTag("growth_history_list"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                // Segmented buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val items = listOf(
                        ChartType.WEIGHT to "Peso",
                        ChartType.HEIGHT to "Altezza",
                        ChartType.HEAD to "Testa"
                    )
                    items.forEach { (type, label) ->
                        val selected = selectedChart == type
                        Button(
                            onClick = { selectedChart = type },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            shape = RoundedCornerShape(8.dp),
                            elevation = if (selected) ButtonDefaults.buttonElevation(defaultElevation = 2.dp) else ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                }
            }

            // Interactive Custom Percentile Chart
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .testTag("percentile_chart_card"),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PercentileChartCanvas(
                            records = records,
                            whoPoints = whoList,
                            birthTimestamp = birthDate,
                            chartType = selectedChart
                        )
                    }
                }
            }

            // Delta analysis and stats
            item {
                val latest = measuredRecords.lastOrNull()
                val previous = measuredRecords.getOrNull(measuredRecords.size - 2)

                if (latest != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Ultima Misurazione", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = when (selectedChart) {
                                        ChartType.WEIGHT -> "${String.format(Locale.US, "%.2f", latest.weightKg)} kg"
                                        ChartType.HEIGHT -> "${String.format(Locale.US, "%.1f", latest.heightCm)} cm"
                                        ChartType.HEAD -> "${String.format(Locale.US, "%.1f", latest.headCircumferenceCm)} cm"
                                    },
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (previous != null) {
                                val delta = when (selectedChart) {
                                    ChartType.WEIGHT -> latest.weightKg - previous.weightKg
                                    ChartType.HEIGHT -> latest.heightCm - previous.heightCm
                                    ChartType.HEAD -> latest.headCircumferenceCm - previous.headCircumferenceCm
                                }
                                val sign = if (delta >= 0) "↑ +" else "↓ "
                                Card(
                                    shape = CircleShape,
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (delta >= 0) AccentPappa else AccentCheckup
                                    )
                                ) {
                                    Text(
                                        text = "$sign${String.format(Locale.US, "%.2f", delta)}",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Text(
                            "Nessuna misurazione registrata per questo dato. Clicca il tasto '+' per aggiungerla.",
                            modifier = Modifier.padding(16.dp),
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // Records History list
            item {
                Text("Storico Misurazioni 📏", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
            }

            items(records.reversed()) { record ->
                val sdf = SimpleDateFormat("dd MMM yyyy", Locale.ITALIAN)
                val dateStr = sdf.format(Date(record.timestamp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dateStr, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("⚖️ ${growthMeasurementLabel(record.weightKg, "kg")}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("📏 ${growthMeasurementLabel(record.heightCm, "cm")}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("🧠 ${growthMeasurementLabel(record.headCircumferenceCm, "cm")}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!record.note.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("📝 ${record.note}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        IconButton(
                            onClick = { if (pendingDeletion == null) pendingDeletion = record },
                            modifier = Modifier.testTag("growth_delete_request_${record.id}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Elimina record", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(40.dp)) }
        }
    }

    pendingDeletion?.let { expected ->
        GrowthRecordDeleteDialog(
            expected = expected,
            onDelete = onDeleteRecord,
            onDismiss = { pendingDeletion = null },
        )
    }

    if (showAddDialog) {
        var weightStr by remember { mutableStateOf("") }
        var heightStr by remember { mutableStateOf("") }
        var headStr by remember { mutableStateOf("") }
        var noteStr by remember { mutableStateOf("") }
        val measurements = parseGrowthMeasurements(weightStr, heightStr, headStr)

        Dialog(onDismissRequest = { showAddDialog = false }) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Aggiungi Misurazione 👶", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                    OutlinedTextField(
                        value = weightStr,
                        onValueChange = { weightStr = it },
                        label = { Text("Peso (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("weight_input")
                    )

                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it },
                        label = { Text("Altezza (cm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("height_input")
                    )

                    OutlinedTextField(
                        value = headStr,
                        onValueChange = { headStr = it },
                        label = { Text("Circonferenza cranica (cm, facoltativa)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("head_input")
                    )

                    OutlinedTextField(
                        value = noteStr,
                        onValueChange = { noteStr = it },
                        label = { Text("Note (es. Visita 4 mesi)") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showAddDialog = false }) {
                            Text("Annulla")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = measurements != null,
                            onClick = {
                                measurements?.let {
                                    onAddRecord(System.currentTimeMillis(), it.weight, it.height, it.head, noteStr)
                                    showAddDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Salva")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PercentileChartCanvas(
    records: List<GrowthRecord>,
    whoPoints: List<WhoDataPoint>,
    birthTimestamp: Long,
    chartType: ChartType
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("growth_canvas")
    ) {
        val width = size.width
        val height = size.height

        // Padding constants
        val padL = 45f
        val padR = 25f
        val padT = 30f
        val padB = 40f

        val graphW = width - padL - padR
        val graphH = height - padT - padB

        // WHO Range calculation
        val minX = 0f
        val maxX = 12f // 12 Months
        val minY = whoPoints.first().p3 * 0.8f
        val maxY = whoPoints.last().p97 * 1.1f

        // Helper to project X, Y coordinates to canvas
        fun getCanvasX(month: Float): Float {
            return padL + ((month - minX) / (maxX - minX)) * graphW
        }

        fun getCanvasY(value: Float): Float {
            return padT + (1f - ((value - minY) / (maxY - minY))) * graphH
        }

        // 1. Draw horizontal background grid
        val gridYSteps = 5
        for (i in 0..gridYSteps) {
            val yVal = minY + i * (maxY - minY) / gridYSteps
            val cy = getCanvasY(yVal)
            drawLine(
                color = outlineColor.copy(alpha = 0.15f),
                start = Offset(padL, cy),
                end = Offset(width - padR, cy),
                strokeWidth = 2f
            )
        }

        // Draw vertical background grid (months)
        for (m in 0..12 step 2) {
            val cx = getCanvasX(m.toFloat())
            drawLine(
                color = outlineColor.copy(alpha = 0.15f),
                start = Offset(cx, padT),
                end = Offset(cx, height - padB),
                strokeWidth = 2f
            )
        }

        // 2. Draw WHO shaded area P3-P97
        val shadedAreaPath = Path().apply {
            moveTo(getCanvasX(whoPoints[0].month.toFloat()), getCanvasY(whoPoints[0].p3))
            for (p in whoPoints) {
                lineTo(getCanvasX(p.month.toFloat()), getCanvasY(p.p3))
            }
            for (p in whoPoints.reversed()) {
                lineTo(getCanvasX(p.month.toFloat()), getCanvasY(p.p97))
            }
            close()
        }
        drawPath(
            path = shadedAreaPath,
            color = primaryColor.copy(alpha = 0.08f)
        )

        // 3. Draw WHO Percentile Curves (P3, P50, P97)
        val p3Path = Path()
        val p50Path = Path()
        val p97Path = Path()

        whoPoints.forEachIndexed { idx, p ->
            val cx = getCanvasX(p.month.toFloat())
            if (idx == 0) {
                p3Path.moveTo(cx, getCanvasY(p.p3))
                p50Path.moveTo(cx, getCanvasY(p.p50))
                p97Path.moveTo(cx, getCanvasY(p.p97))
            } else {
                p3Path.lineTo(cx, getCanvasY(p.p3))
                p50Path.lineTo(cx, getCanvasY(p.p50))
                p97Path.lineTo(cx, getCanvasY(p.p97))
            }
        }

        drawPath(
            path = p3Path,
            color = primaryColor.copy(alpha = 0.4f),
            style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f))
        )
        drawPath(
            path = p50Path,
            color = primaryColor.copy(alpha = 0.6f),
            style = Stroke(width = 4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f))
        )
        drawPath(
            path = p97Path,
            color = primaryColor.copy(alpha = 0.4f),
            style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f))
        )

        // 4. Draw Baby's actual records
        val measuredRecords = growthSeries(records, chartType)
        if (measuredRecords.isNotEmpty()) {
            val babyPath = Path()
            val points = mutableListOf<Offset>()

            measuredRecords.forEach { record ->
                // calculate age in months for the record
                val ageMonths = (((record.timestamp - birthTimestamp) / (30.4375 * 24.0 * 60.0 * 60.0 * 1000.0)).coerceAtLeast(0.0)).toFloat()
                val value = when (chartType) {
                    ChartType.WEIGHT -> record.weightKg.toFloat()
                    ChartType.HEIGHT -> record.heightCm.toFloat()
                    ChartType.HEAD -> record.headCircumferenceCm.toFloat()
                }

                val cx = getCanvasX(ageMonths)
                val cy = getCanvasY(value)
                if (!cx.isFinite() || !cy.isFinite()) return@forEach
                if (points.isEmpty()) {
                    babyPath.moveTo(cx, cy)
                } else {
                    babyPath.lineTo(cx, cy)
                }
                points.add(Offset(cx, cy))
            }

            drawPath(
                path = babyPath,
                color = primaryColor,
                style = Stroke(width = 8f, cap = StrokeCap.Round)
            )

            // Draw circular dot at each baby point
            points.forEach { pt ->
                drawCircle(
                    color = primaryColor,
                    radius = 12f,
                    center = pt
                )
                drawCircle(
                    color = Color.White,
                    radius = 6f,
                    center = pt
                )
            }
        }

        // 5. Draw axes lines
        drawLine(
            color = outlineColor,
            start = Offset(padL, padT),
            end = Offset(padL, height - padB),
            strokeWidth = 3f
        )
        drawLine(
            color = outlineColor,
            start = Offset(padL, height - padB),
            end = Offset(width - padR, height - padB),
            strokeWidth = 3f
        )
    }
}


/** Confirm the displayed row only; never retry a potentially completed delete blindly. */
@Composable
internal fun GrowthRecordDeleteDialog(
    expected: GrowthRecord,
    onDelete: suspend (GrowthRecord) -> Boolean,
    onDismiss: () -> Unit,
) {
    var busy by remember(expected) { mutableStateOf(false) }
    var error by remember(expected) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val date = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.ITALIAN).format(Date(expected.timestamp))

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Eliminare questa misurazione?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(date)
                Text("Peso: ${expected.weightKg} kg · Altezza: ${expected.heightCm} cm · Circonferenza: ${expected.headCircumferenceCm} cm")
                Text("La misurazione selezionata verrà eliminata dallo storico.")
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (error == null) {
                Button(
                    enabled = !busy,
                    modifier = Modifier.testTag("growth_delete_confirm"),
                    onClick = {
                        if (busy || error != null) return@Button
                        busy = true
                        scope.launch {
                            try {
                                if (onDelete(expected)) onDismiss()
                                else error = "La misurazione è cambiata o non esiste più. Chiudi e verifica lo storico."
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                error = "Eliminazione non confermata. Chiudi e verifica lo storico."
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) { Text("Elimina") }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                modifier = Modifier.testTag("growth_delete_cancel"),
                onClick = { if (!busy) onDismiss() }
            ) { Text(if (error == null) "Annulla" else "Chiudi") }
        }
    )
}

// ==========================================
// 2. TIMELINE OF EVOLUTIONARY MILESTONES
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MilestoneTimelineScreen(
    milestones: List<Milestone>,
    onBackClick: () -> Unit,
    onAddMilestone: (title: String, description: String?, category: String, timestamp: Long, photo: String, isSuggested: Boolean) -> Unit,
    onDeleteMilestone: suspend (Milestone) -> Boolean,
    onUpdateMilestone: (Milestone, Milestone) -> Unit,
    writeState: MilestoneWriteState,
    onAcknowledgeWrite: (MilestoneWriteState) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedMilestoneForDetails by remember { mutableStateOf<Milestone?>(null) }

    // Only the confirmed receipt may close a memory editor automatically.
    LaunchedEffect(writeState, showAddDialog) {
        if (showAddDialog && writeState is MilestoneWriteState.Saved) {
            showAddDialog = false
            onAcknowledgeWrite(writeState)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Libro dei Ricordi 🌟", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Indietro")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            if (writeState == MilestoneWriteState.Idle) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_milestone_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Nuovo Ricordo")
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            if (!showAddDialog && writeState != MilestoneWriteState.Idle) {
                // A receipt survives rotation/navigation. Keep the actual timeline
                // visible so the user can inspect it before acknowledging uncertainty.
                Card(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        val confirmed = writeState is MilestoneWriteState.Saved
                        when (writeState) {
                            is MilestoneWriteState.Saving -> Text("Salvataggio in corso…")
                            is MilestoneWriteState.Saved, is MilestoneWriteState.Unconfirmed -> {
                                Text(if (confirmed) "Ricordo salvato" else "Salvataggio non confermato",
                                    fontWeight = FontWeight.Bold)
                                Text(if (confirmed) "Il ricordo è stato registrato." else "Controlla la cronologia sotto prima di un nuovo inserimento: il salvataggio potrebbe essere già avvenuto.")
                                TextButton(
                                    modifier = Modifier.testTag("milestone_write_ack"),
                                    onClick = { onAcknowledgeWrite(writeState) }
                                ) { Text(if (confirmed) "OK" else "Ho verificato la cronologia") }
                            }
                            MilestoneWriteState.Idle -> Unit
                        }
                    }
                }
            }
            if (milestones.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (writeState == MilestoneWriteState.Idle) "Crea una pietra miliare toccando il tasto +." else "Nessun ricordo visibile.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item { Spacer(modifier = Modifier.height(12.dp)) }
                    items(milestones) { item ->
                        MilestoneTimelineItem(
                            item = item,
                            onClick = { selectedMilestoneForDetails = item }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMilestoneDialog(
            onDismiss = { showAddDialog = false },
            onSave = onAddMilestone,
            writeState = writeState
        )
    }

    if (selectedMilestoneForDetails != null) {
        val mil = selectedMilestoneForDetails!!
        MilestoneDetailDialog(
            milestone = mil,
            onDismiss = { selectedMilestoneForDetails = null },
            onDelete = onDeleteMilestone,
            onUpdate = { updated ->
                onUpdateMilestone(mil, updated)
                selectedMilestoneForDetails = null
            }
        )
    }
}

@Composable
fun MilestoneTimelineItem(item: Milestone, onClick: () -> Unit) {
    val context = LocalContext.current
    val color = when (item.category) {
        "MOTORIO" -> AccentPappa
        "COGNITIVO" -> AccentNanna
        "SOCIALE" -> AccentPannolino
        else -> AccentCheckup
    }
    val emoji = when (item.category) {
        "MOTORIO" -> "🏃"
        "COGNITIVO" -> "🧠"
        "SOCIALE" -> "👋"
        else -> "🗣️"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Timeline bullet with connecting line drawing
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(48.dp)
        ) {
            Card(
                shape = CircleShape,
                colors = CardDefaults.cardColors(containerColor = color),
                modifier = Modifier.size(48.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(emoji, fontSize = 20.sp)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            // vertical line dash or line
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(60.dp)
                    .background(color.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
            )
        }

        // Timeline item description card
        Card(
            modifier = Modifier
                .weight(1f)
                .testTag("milestone_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (item.isAiSuggested) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface
            ),
            border = if (item.isAiSuggested) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) else null
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (item.isAiSuggested) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "🎯 Tra poco",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                val sdf = SimpleDateFormat("dd MMMM yyyy", Locale.ITALIAN)
                Text(
                    text = sdf.format(Date(item.timestamp)),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!item.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = item.description,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (item.photoPaths.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    DiaryPhoto(item.photoPaths, "Milestone photo", Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(12.dp)))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMilestoneDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, desc: String?, category: String, timestamp: Long, photo: String, isSuggested: Boolean) -> Unit,
    writeState: MilestoneWriteState
) {
    val busy = writeState is MilestoneWriteState.Saving
    val canEdit = writeState == MilestoneWriteState.Idle
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("MOTORIO") }

    val categories = listOf("MOTORIO", "COGNITIVO", "SOCIALE", "LINGUAGGIO")

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Registra Pietra Miliare 🌟", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nome Pietra Miliare (es. Primi passi)") },
                    enabled = canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("milestone_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Racconto / Diario (opzionale)") },
                    enabled = canEdit,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Seleziona Categoria", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            enabled = canEdit,
                            label = { Text(cat) }
                        )
                    }
                }

                Text("Per le foto reali usa l'album fotografico.", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (writeState is MilestoneWriteState.Unconfirmed) {
                    Text("Salvataggio non confermato. Chiudi e controlla la cronologia prima di riprovare.",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("milestone_write_error"))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        enabled = !busy,
                        onClick = { if (!busy) onDismiss() },
                        modifier = Modifier.testTag("milestone_write_cancel")
                    ) {
                        Text(if (writeState is MilestoneWriteState.Unconfirmed) "Chiudi e verifica" else "Annulla")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = canEdit && title.isNotBlank(),
                        onClick = {
                            if (canEdit && title.isNotBlank()) {
                                onSave(title, description, selectedCategory, System.currentTimeMillis(), "", false)
                            }
                        },
                        modifier = Modifier.testTag("milestone_write_save"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(if (busy) "Salvataggio…" else "Salva")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MilestoneDetailDialog(
    milestone: Milestone,
    onDismiss: () -> Unit,
    onDelete: suspend (Milestone) -> Boolean,
    onUpdate: (Milestone) -> Unit
) {
    val context = LocalContext.current
    var isEditing by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember(milestone) { mutableStateOf(false) }
    var deleteBusy by remember(milestone) { mutableStateOf(false) }
    var deleteError by remember(milestone) { mutableStateOf<String?>(null) }
    val deleteScope = rememberCoroutineScope()

    // Editable States
    var editedTitle by remember { mutableStateOf(milestone.title) }
    var editedDesc by remember { mutableStateOf(milestone.description ?: "") }
    var editedCategory by remember { mutableStateOf(milestone.category) }
    var editedTimestamp by remember { mutableStateOf(milestone.timestamp) }

    val categories = listOf("MOTORIO", "COGNITIVO", "SOCIALE", "LINGUAGGIO")
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.ITALIAN) }

    Dialog(onDismissRequest = { if (!showDeleteConfirmation && !deleteBusy) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!isEditing) {
                    // ==================== VIEW MODE ====================
                    Text(
                        text = milestone.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )

                    val sdf = SimpleDateFormat("EEEE dd MMMM yyyy", Locale.ITALIAN)
                    Text(
                        text = sdf.format(Date(milestone.timestamp)),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.secondaryContainer,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = milestone.category,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    if (milestone.photoPaths.isNotBlank()) {
                        DiaryPhoto(milestone.photoPaths, "Milestone photo detail", Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(16.dp)))
                    }

                    if (!milestone.description.isNullOrBlank()) {
                        Text(
                            text = milestone.description,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }

                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { if (!showDeleteConfirmation && !deleteBusy) showDeleteConfirmation = true },
                            enabled = !showDeleteConfirmation && !deleteBusy,
                            modifier = Modifier.testTag("milestone_delete_request"),
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Elimina")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Elimina")
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !showDeleteConfirmation && !deleteBusy,
                                modifier = Modifier.testTag("milestone_detail_edit"),
                                onClick = { if (!showDeleteConfirmation && !deleteBusy) isEditing = true }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Modifica", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Modifica")
                            }
                            Button(
                                enabled = !showDeleteConfirmation && !deleteBusy,
                                modifier = Modifier.testTag("milestone_detail_close"),
                                onClick = { if (!showDeleteConfirmation && !deleteBusy) onDismiss() }
                            ) {
                                Text("Chiudi")
                            }
                        }
                    }
                } else {
                    // ==================== EDIT MODE ====================
                    Text(
                        text = "Modifica Ricordo 📝",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it },
                        label = { Text("Titolo") },
                        modifier = Modifier.fillMaxWidth().testTag("edit_milestone_title"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = editedDesc,
                        onValueChange = { editedDesc = it },
                        label = { Text("Descrizione / Racconto") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    // Date Select
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Data",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable {
                                    val calendar = Calendar.getInstance().apply { timeInMillis = editedTimestamp }
                                    android.app.DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            val newCal = Calendar.getInstance().apply {
                                                set(Calendar.YEAR, year)
                                                set(Calendar.MONTH, month)
                                                set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                            }
                                            editedTimestamp = newCal.timeInMillis
                                        },
                                        calendar.get(Calendar.YEAR),
                                        calendar.get(Calendar.MONTH),
                                        calendar.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dateFormat.format(Date(editedTimestamp)),
                                    fontSize = 14.sp
                                )
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Cambia data",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Category FilterChips
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Categoria",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { cat ->
                                FilterChip(
                                    selected = editedCategory == cat,
                                    onClick = { editedCategory = cat },
                                    label = { Text(cat, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { isEditing = false }) {
                            Text("Annulla")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (editedTitle.trim().isNotEmpty()) {
                                    onUpdate(
                                        milestone.copy(
                                            title = editedTitle.trim(),
                                            description = if (editedDesc.trim().isEmpty()) null else editedDesc.trim(),
                                            category = editedCategory,
                                            timestamp = editedTimestamp
                                        )
                                    )
                                    isEditing = false
                                } else {
                                    Toast.makeText(context, "Il titolo non può essere vuoto", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Salva", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Salva")
                        }
                    }
                }
            }
        }
    }
    if (showDeleteConfirmation) {
        fun dismissConfirmation() {
            if (deleteBusy) return
            if (deleteError == null) showDeleteConfirmation = false else onDismiss()
        }
        AlertDialog(
            onDismissRequest = { dismissConfirmation() },
            title = { Text("Eliminare questo ricordo?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(milestone.title)
                    Text(dateFormat.format(Date(milestone.timestamp)))
                    Text("Il ricordo selezionato verrà eliminato dallo storico.")
                    deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                if (deleteError == null) {
                    Button(
                        enabled = !deleteBusy,
                        modifier = Modifier.testTag("milestone_delete_confirm"),
                        onClick = {
                            if (deleteBusy || deleteError != null) return@Button
                            deleteBusy = true
                            deleteScope.launch {
                                try {
                                    if (onDelete(milestone)) onDismiss()
                                    else deleteError = "Il ricordo è cambiato o non esiste più. Chiudi e verifica lo storico."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    deleteError = "Eliminazione non confermata. Chiudi e verifica lo storico."
                                } finally {
                                    deleteBusy = false
                                }
                            }
                        }
                    ) { Text("Elimina") }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !deleteBusy,
                    modifier = Modifier.testTag("milestone_delete_cancel"),
                    onClick = { dismissConfirmation() }
                ) { Text(if (deleteError == null) "Annulla" else "Chiudi") }
            }
        )
    }
}

// ==========================================
// 3. DIARIO FOTOGRAFICO (PHOTO BOOK ALBUM)
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoBookScreen(
    photos: List<PhotoEntry>,
    onBackClick: () -> Unit,
    onAddPhoto: suspend (uri: Uri, caption: String?, tag: String) -> Boolean,
    onDeletePhoto: (PhotoEntry) -> Unit
) {
    var selectedTagFilter by remember { mutableStateOf<String?>("TUTTI") }
    var selectedPhotoDetail by remember { mutableStateOf<PhotoEntry?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    val tags = listOf("TUTTI", "MILESTONE", "QUOTIDIANO", "MEDICO", "FAMIGLIA")
    val filteredPhotos = if (selectedTagFilter == "TUTTI") photos else photos.filter { it.tag == selectedTagFilter }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diario fotografico 📸", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Indietro")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showImportDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("camera_scatto_fab")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Importa foto")
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Horizontal Tag Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tags.forEach { tag ->
                    val selected = selectedTagFilter == tag
                    FilterChip(
                        selected = selected,
                        onClick = { selectedTagFilter = tag },
                        label = { Text(tag) }
                    )
                }
            }

            if (filteredPhotos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Nessuna foto inserita in questo album.")
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredPhotos) { photo ->
                        PhotoBookGridItem(
                            photo = photo,
                            onClick = { selectedPhotoDetail = photo }
                        )
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        PhotoImportDialog(
            onDismiss = { showImportDialog = false },
            onImport = onAddPhoto
        )
    }

    if (selectedPhotoDetail != null) {
        val ph = selectedPhotoDetail!!
        PhotoDetailDialog(
            photo = ph,
            onDismiss = { selectedPhotoDetail = null },
            onDelete = {
                onDeletePhoto(ph)
                selectedPhotoDetail = null
            }
        )
    }
}

@Composable
fun PhotoBookGridItem(photo: PhotoEntry, onClick: () -> Unit) {
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("photo_grid_item")
    ) {
        DiaryPhoto(photo.localPath, "Photo thumbnail", Modifier.fillMaxSize())

        // Tag label overlay in bottom
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.4f))
                .align(Alignment.BottomCenter)
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = photo.tag,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun PhotoImportDialog(
    onDismiss: () -> Unit,
    onImport: suspend (uri: Uri, caption: String?, tag: String) -> Boolean,
) {
    var caption by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf("QUOTIDIANO") }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selected ->
        uri = selected
        error = false
    }
    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Importa foto", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Seleziona un JPEG reale (massimo 16 MB). Rimane nella memoria privata dell'app.")
                OutlinedButton(onClick = { picker.launch("image/jpeg") }, enabled = !busy) {
                    Text(if (uri == null) "Scegli JPEG" else "JPEG selezionato · cambia")
                }
                OutlinedTextField(value = caption, onValueChange = { caption = it }, enabled = !busy,
                    label = { Text("Didascalia della foto") }, modifier = Modifier.fillMaxWidth().testTag("photo_caption_input"))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("QUOTIDIANO", "MILESTONE", "MEDICO", "FAMIGLIA").forEach { tag ->
                        FilterChip(selected = tag == selectedTag, onClick = { selectedTag = tag },
                            enabled = !busy, label = { Text(tag) })
                    }
                }
                if (error) Text("Impossibile importare il JPEG. Nessuna foto fittizia è stata inserita.",
                    color = MaterialTheme.colorScheme.error)
                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !busy) { Text("Annulla") }
                    Button(enabled = uri != null && !busy, onClick = {
                        val selected = uri ?: return@Button
                        busy = true
                        error = false
                        scope.launch {
                            if (onImport(selected, caption.ifBlank { null }, selectedTag)) onDismiss()
                            else { error = true; busy = false }
                        }
                    }) { Text("Salva") }
                }
            }
        }
    }
}

@Composable
fun PhotoDetailDialog(
    photo: PhotoEntry,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var showShareWarning by remember(photo.id) { mutableStateOf(false) }
    var showDeleteWarning by remember(photo) { mutableStateOf(false) }
    var deleteSubmitted by remember(photo) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    DiaryPhoto(photo.localPath, "Photo detail", Modifier.fillMaxSize())
                }

                photo.caption?.let {
                    Text(
                        text = "\"$it\"",
                        fontStyle = FontStyle.Italic,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val sdf = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.ITALIAN)
                Text(
                    text = "Registrato il ${sdf.format(Date(photo.timestamp))}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { if (!deleteSubmitted) showDeleteWarning = true },
                        enabled = !deleteSubmitted,
                        modifier = Modifier.testTag("photo_delete_request"),
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Elimina")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Elimina")
                    }

                    Row {
                        val shareable = PhotoAlbumStorage.existingPhoto(File(context.filesDir, "photos"), photo.localPath)
                        IconButton(enabled = shareable != null, onClick = { showShareWarning = true }) {
                            Icon(Icons.Default.Share, contentDescription = "Condividi foto")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = onDismiss) {
                            Text("Chiudi")
                        }
                    }
                }
            }
        }
    }
    if (showDeleteWarning) {
        AlertDialog(
            onDismissRequest = { showDeleteWarning = false },
            title = { Text("Eliminare questa foto?") },
            text = { Text("La voce sarà rimossa dal diario. La copia locale originale, se non collegata ad altri ricordi, verrà eliminata e non potrà essere recuperata dal diario.") },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteWarning = false },
                    modifier = Modifier.testTag("photo_delete_cancel")
                ) { Text("Annulla") }
            },
            confirmButton = {
                TextButton(
                    enabled = !deleteSubmitted,
                    onClick = {
                        if (!deleteSubmitted) {
                            deleteSubmitted = true
                            showDeleteWarning = false
                            onDelete()
                        }
                    },
                    modifier = Modifier.testTag("photo_delete_confirm")
                ) { Text("Elimina foto") }
            },
        )
    }
    if (showShareWarning) {
        AlertDialog(
            onDismissRequest = { showShareWarning = false },
            title = { Text("Condividi foto originale?") },
            text = { Text("Il JPEG originale può contenere dati EXIF, come data, dispositivo e posizione GPS. " +
                "Questi dati non vengono rimossi: la foto sarà disponibile all'app che scegli. " +
                "Condividila soltanto se vuoi trasmettere anche queste informazioni.") },
            dismissButton = {
                TextButton(onClick = { showShareWarning = false }) { Text("Annulla") }
            },
            confirmButton = {
                TextButton(onClick = {
                    showShareWarning = false
                    try {
                        val file = PhotoAlbumStorage.existingPhoto(File(context.filesDir, "photos"), photo.localPath)
                            ?: throw IllegalStateException("Foto non disponibile")
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Condividi foto"))
                    } catch (_: Exception) {
                        Toast.makeText(context, "Condivisione non disponibile", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Continua") }
            },
        )
    }
}


// ==========================================
// 4. WEEKLY REPORT GENERATOR (PDF & IN-APP VIEW)
// ==========================================
internal object WeeklyReportService {
    fun generatePdfReport(context: Context, report: DiaryWeekReport): File? {
        val pdfDocument = try { PdfDocument() } catch (_: Exception) { return null }
        var output: File? = null
        var completed = false
        return try {
            val page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            try {
                val canvas = page.canvas
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                canvas.drawColor(android.graphics.Color.WHITE)
                paint.color = android.graphics.Color.parseColor("#7EB8DA")
                canvas.drawRect(0f, 0f, 595f, 120f, paint)
                paint.color = android.graphics.Color.WHITE
                paint.textSize = 26f
                paint.isFakeBoldText = true
                canvas.drawText("Report settimanale — GenitoriAI", 40f, 54f, paint)
                paint.textSize = 14f
                paint.isFakeBoldText = false
                canvas.drawText("Periodo: ${report.periodLabel}", 40f, 82f, paint)
                paint.textSize = 12f
                canvas.drawText("Ultimi 7 giorni di calendario, incluso oggi fino alla generazione", 40f, 103f, paint)

                var y = 154f
                fun section(title: String, rows: List<String>) {
                    paint.color = android.graphics.Color.BLACK
                    paint.textSize = 18f
                    paint.isFakeBoldText = true
                    canvas.drawText(title, 40f, y, paint)
                    y += 27f
                    paint.textSize = 14f
                    paint.isFakeBoldText = false
                    for (row in rows) {
                        var line = ""
                        for (word in ("• $row").split(" ")) {
                            val next = if (line.isEmpty()) word else "$line $word"
                            if (line.isNotEmpty() && paint.measureText(next) > 475f) {
                                canvas.drawText(line, 60f, y, paint)
                                y += 19f
                                line = word
                            } else {
                                line = next
                            }
                        }
                        if (line.isNotEmpty()) {
                            canvas.drawText(line, 60f, y, paint)
                            y += 20f
                        }
                    }
                    y += 23f
                }
                section("Riepilogo attività settimanali", if (report.diary.hasData) report.diary.lines() else listOf("Nessun evento del diario registrato nel periodo."))
                section("Misure di crescita registrate", report.growthLines())
                section("Traguardi registrati", listOf("Pietre miliari nel periodo: ${report.milestonesCount}"))
                section("Informazioni aggiuntive", listOf("Nessuna analisi AI effettuata.", "Solo dati registrati; nessun obiettivo o valutazione di salute."))
                paint.textSize = 10f
                paint.color = android.graphics.Color.GRAY
                canvas.drawText("Generato da GenitoriAI - riepilogo dei dati registrati", 40f, 800f, paint)
            } finally {
                pdfDocument.finishPage(page)
            }
            // FileProvider exposes this cache file only through the user's explicit share grant.
            val file = File.createTempFile("weekly_report_", ".pdf", context.cacheDir)
            output = file
            FileOutputStream(file).use { stream -> pdfDocument.writeTo(stream) }
            if (file.length() <= 0L) throw java.io.IOException("Empty weekly report")
            completed = true
            file
        } catch (_: Exception) {
            null
        } finally {
            try { pdfDocument.close() } catch (_: Exception) { }
            if (!completed) output?.delete()
        }
    }
}
