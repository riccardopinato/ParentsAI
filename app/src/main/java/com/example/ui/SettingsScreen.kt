package com.example.ui

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BabyDatabase
import com.example.data.BabyProfile
import com.example.service.BackupPreviewException
import com.example.service.BackupPreviewProblem
import com.example.service.BackupService
import com.example.service.LegacyBackupSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.coroutineContext
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    profile: BabyProfile?,
    onBackClick: () -> Unit,
    onUpdateProfile: suspend (BabyProfile, String, Long, String, Boolean) -> Boolean
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val babyDao = remember { BabyDatabase.getDatabase(context).babyDao() }

    // Backup & Size states
    var photosFolderSize by remember { mutableStateOf("Calcolo...") }
    var isLoading by remember { mutableStateOf(false) }
    var loadingText by remember { mutableStateOf("") }
    var backupPreview by remember { mutableStateOf<LegacyBackupSummary?>(null) }
    var backupPreviewProblem by remember { mutableStateOf<BackupPreviewProblem?>(null) }

    // Profile form states
    var babyName by remember(profile) { mutableStateOf(profile?.name ?: "Noah") }
    var selectedBirthdate by remember(profile) { mutableStateOf(profile?.birthDateTimestamp ?: (System.currentTimeMillis() - 120L * 24 * 3600 * 1000)) }
    var feedingType by remember(profile) { mutableStateOf(profile?.feedingType ?: "MIXED") }
    var isMale by remember(profile) { mutableStateOf(profile?.isMale ?: true) }

    var profileSaving by remember { mutableStateOf(false) }
    var profileSaveFailed by remember(profile) { mutableStateOf(false) }

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.ITALIAN) }

    // Loader logic for folders size
    LaunchedEffect(Unit) {
        photosFolderSize = BackupService.getPhotosFolderSize(context)
    }

    val previewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && !isLoading) {
            backupPreview = null
            backupPreviewProblem = null
            isLoading = true
            loadingText = context.getString(R.string.backup_preview_loading)
            coroutineScope.launch {
                try {
                    backupPreview = withContext(Dispatchers.IO) {
                        val ioContext = coroutineContext
                        BackupService.inspectLegacyBackup(context, uri) { ioContext.ensureActive() }
                    }
                } catch (e: BackupPreviewException) {
                    backupPreviewProblem = e.problem
                } catch (_: IOException) {
                    backupPreviewProblem = BackupPreviewProblem.UNREADABLE
                } catch (_: SecurityException) {
                    backupPreviewProblem = BackupPreviewProblem.UNREADABLE
                } finally {
                    isLoading = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impostazioni ⚙️", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Indietro")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { Spacer(modifier = Modifier.height(8.dp)) }

                // 1. PROFILE SECTION
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Profilo del Bambino 🍼",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            OutlinedTextField(
                                value = babyName,
                                enabled = !profileSaving,
                                onValueChange = { babyName = it },
                                label = { Text("Nome Bambino") },
                                modifier = Modifier.fillMaxWidth().testTag("settings_baby_name_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )

                            // Birth Date Selection
                            Column {
                                Text(
                                    text = "Data di Nascita",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .clickable(enabled = !profileSaving) {
                                            val calendar = Calendar.getInstance().apply { timeInMillis = selectedBirthdate }
                                            DatePickerDialog(
                                                context,
                                                { _, year, month, dayOfMonth ->
                                                    val newCal = Calendar.getInstance().apply {
                                                        set(Calendar.YEAR, year)
                                                        set(Calendar.MONTH, month)
                                                        set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                                    }
                                                    selectedBirthdate = newCal.timeInMillis
                                                },
                                                calendar.get(Calendar.YEAR),
                                                calendar.get(Calendar.MONTH),
                                                calendar.get(Calendar.DAY_OF_MONTH)
                                            ).show()
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CalendarToday,
                                                contentDescription = "Data",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = dateFormat.format(Date(selectedBirthdate)),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Modifica data",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            // Feeding style
                            Column {
                                Text(
                                    text = "Tipo Alimentazione",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val items = listOf(
                                        "BREAST" to "Seno",
                                        "FORMULA" to "Formula",
                                        "SOLIDS" to "Solidi",
                                        "MIXED" to "Misto"
                                    )
                                    items.forEach { (type, label) ->
                                        val selected = feedingType == type
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                                )
                                                .clickable(enabled = !profileSaving) { feedingType = type }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            // Gender Selection
                            Column {
                                Text(
                                    text = "Sesso",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    // Maschietto
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isMale) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                            .clickable(enabled = !profileSaving) { isMale = true }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Maschietto 👦",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isMale) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Femminuccia
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (!isMale) Color(0xFFFF4081) else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                            .clickable(enabled = !profileSaving) { isMale = false }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Femminuccia 👧",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (!isMale) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (profileSaveFailed) {
                                Text("Salvataggio non confermato. Esci e verifica il profilo prima di riprovare.",
                                    color = MaterialTheme.colorScheme.error)
                            }
                            Button(
                                enabled = profile != null && !profileSaving && !profileSaveFailed && babyName.isNotBlank(),
                                onClick = {
                                    val expected = profile ?: return@Button
                                    if (profileSaving || profileSaveFailed || babyName.isBlank()) return@Button
                                    val submittedName = babyName.trim()
                                    val submittedDate = selectedBirthdate
                                    val submittedType = feedingType
                                    val submittedSex = isMale
                                    profileSaving = true
                                    coroutineScope.launch {
                                        try {
                                            if (onUpdateProfile(expected, submittedName, submittedDate, submittedType, submittedSex)) {
                                                Toast.makeText(context, "Profilo aggiornato con successo ✨", Toast.LENGTH_SHORT).show()
                                            } else {
                                                profileSaveFailed = true
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            profileSaveFailed = true
                                        } finally {
                                            profileSaving = false
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("save_profile_button")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "Salva")
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (profileSaving) "Salvataggio…" else "Salva Profilo")
                            }
                        }
                    }
                }

                // 2. BACKUP & RESTORE SECTION
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.backup_export_section_title),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                text = "Spazio occupato dalle foto: $photosFolderSize",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )

                            Text(
                                text = stringResource(R.string.backup_export_privacy_notice),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Backup Tile 1: Full Backup
                            SettingsActionRow(
                                icon = Icons.Default.CloudUpload,
                                title = "Backup completo",
                                subtitle = "Esporta foto, milestone e misure in un file ZIP",
                                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    isLoading = true
                                    loadingText = "Creazione backup completo..."
                                    coroutineScope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) {
                                                BackupService.createBackup(context, babyDao, babyName, true)
                                            }
                                            BackupService.shareBackup(context, file)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Errore backup: ${e.message}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                }
                            )

                            // Backup Tile 2: Light Backup
                            SettingsActionRow(
                                icon = Icons.Default.CloudUpload,
                                title = "Backup leggero (solo dati)",
                                subtitle = "Esporta solo i dati di testo (JSON), senza foto",
                                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                iconColor = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    isLoading = true
                                    loadingText = "Creazione backup leggero..."
                                    coroutineScope.launch {
                                        try {
                                            val file = withContext(Dispatchers.IO) {
                                                BackupService.createBackup(context, babyDao, babyName, false)
                                            }
                                            BackupService.shareBackup(context, file)
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Errore backup: ${e.message}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                }
                            )

                            SettingsActionRow(
                                icon = Icons.Default.CloudDownload,
                                title = stringResource(R.string.backup_preview_title),
                                subtitle = stringResource(R.string.backup_preview_subtitle),
                                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                iconColor = MaterialTheme.colorScheme.tertiary,
                                onClick = { if (!isLoading) previewLauncher.launch("application/zip") }
                            )

                            // Backup Tile 4: Clean old backups
                            SettingsActionRow(
                                icon = Icons.Default.Delete,
                                title = "Pulisci backup vecchi",
                                subtitle = stringResource(R.string.backup_cleanup_cache_scope),
                                iconContainerColor = MaterialTheme.colorScheme.errorContainer,
                                iconColor = MaterialTheme.colorScheme.error,
                                onClick = {
                                    isLoading = true
                                    loadingText = "Pulizia in corso..."
                                    coroutineScope.launch {
                                        try {
                                            val result = withContext(Dispatchers.IO) {
                                                BackupService.cleanupOldBackups(context, 30)
                                            }
                                            val message = when {
                                                !result.inventoryConfirmed ->
                                                    "Impossibile verificare la cartella dei backup. La pulizia non è confermata."
                                                result.unconfirmedCount > 0 ->
                                                    "Rimossi ${result.deletedCount} backup. ${result.unconfirmedCount} file non verificati o non rimossi: la pulizia è incompleta."
                                                result.deletedCount > 0 ->
                                                    "Rimossi ${result.deletedCount} file di backup obsoleti 🧹"
                                                else -> "Nessun backup obsoleto da rimuovere ✨"
                                            }
                                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Pulizia backup non confermata.", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                // 3. APP INFO
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Informazioni ℹ️",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            InfoRow(label = "Applicazione", value = "GenitoriAI")
                            InfoRow(label = "Versione", value = "1.0.0")
                            InfoRow(label = "Bambino in monitoraggio", value = babyName)
                            InfoRow(label = "Piattaforma", value = "Android Native (Compose)")
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(40.dp)) }
            }

            // Spinner loader overlay
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = loadingText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            val preview = backupPreview
            val problem = backupPreviewProblem
            if (preview != null || problem != null) {
                val dismiss = { backupPreview = null; backupPreviewProblem = null }
                AlertDialog(
                    onDismissRequest = dismiss,
                    title = { Text(stringResource(R.string.backup_preview_title)) },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (preview != null) {
                                Text(stringResource(
                                    if (preview.full) R.string.backup_preview_full else R.string.backup_preview_light
                                ))
                                Text(stringResource(
                                    if (preview.profilePresent) R.string.backup_preview_profile_present
                                    else R.string.backup_preview_profile_absent
                                ))
                                Text(stringResource(
                                    R.string.backup_preview_records, preview.logs, preview.routines,
                                    preview.milestones, preview.growthRecords
                                ))
                                Text(stringResource(
                                    R.string.backup_preview_photos, preview.photosIndexed, preview.photoFilesPresent
                                ))
                                if (preview.bundledWithoutFile > 0) {
                                    Text(stringResource(R.string.backup_preview_bundled_photos, preview.bundledWithoutFile))
                                }
                                if (preview.full && preview.missingPhotoFiles > 0) {
                                    Text(stringResource(R.string.backup_preview_photo_warning, preview.missingPhotoFiles))
                                }
                                Text(stringResource(R.string.backup_preview_legacy_notice))
                            } else if (problem != null) {
                                Text(stringResource(when (problem) {
                                    BackupPreviewProblem.UNRECOGNIZED -> R.string.backup_preview_unknown
                                    BackupPreviewProblem.DAMAGED -> R.string.backup_preview_damaged
                                    BackupPreviewProblem.TOO_LARGE -> R.string.backup_preview_large
                                    BackupPreviewProblem.UNREADABLE -> R.string.backup_preview_unreadable
                                }))
                            }
                            Text(stringResource(R.string.backup_preview_no_changes))
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = dismiss) { Text(stringResource(R.string.backup_preview_close)) }
                    }
                )
            }
        }
    }
}

@Composable
fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    iconContainerColor: Color,
    iconColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(iconContainerColor, shape = RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = iconColor, modifier = Modifier.size(20.dp))
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = "Procedi",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Normal
        )
        Text(
            text = value,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    }
}
