package com.example.ui

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.with
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.data.completedAgeMonths
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.example.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun OnboardingScreen(
    saving: Boolean = false,
    saveError: Boolean = false,
    onComplete: (name: String, birthDateMs: Long, isMale: Boolean, feedingType: String) -> Unit
) {
    val context = LocalContext.current
    var currentStep by rememberSaveable { mutableStateOf(0) }
    
    // States
    var babyName by rememberSaveable { mutableStateOf("") }
    var birthDate by rememberSaveable { mutableStateOf<Long?>(null) }
    var feedingType by rememberSaveable { mutableStateOf<String?>(null) }
    var isMale by rememberSaveable { mutableStateOf(true) }

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale.ITALIAN) }
    
    val ageInMonths = birthDate?.let { completedAgeMonths(it) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(2f))

            // Icon
            Text(
                text = "🍼",
                fontSize = 64.sp,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Text(
                text = "Benvenuto in GenitoriAI",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Iniziamo a conoscere il tuo bambino!",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.weight(1f))

            // Step Indicator dots
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                repeat(4) { i ->
                    val isActive = i == currentStep
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(if (isActive) 28.dp else 10.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(
                                if (isActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Step Content switcher
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(4f),
                contentAlignment = Alignment.TopCenter
            ) {
                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = {
                        fadeIn() with fadeOut()
                    },
                    label = "step_transition"
                ) { step ->
                    when (step) {
                        0 -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Come si chiama il tuo bambino?",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(bottom = 24.dp)
                                )

                                OutlinedTextField(
                                    value = babyName,
                                    onValueChange = { babyName = it },
                                    placeholder = { Text("Nome del bambino", fontSize = 18.sp) },
                                    textStyle = LocalTextStyle.current.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    keyboardOptions = KeyboardOptions(
                                        imeAction = ImeAction.Done
                                    ),
                                    singleLine = true,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_baby_name_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    )
                                )
                            }
                        }
                        1 -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Quando è nato?",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(bottom = 24.dp)
                                )

                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_birth_date")
                                        .clickable {
                                            val calendar = Calendar.getInstance().apply { birthDate?.let { timeInMillis = it } }
                                            DatePickerDialog(
                                                context,
                                                { _, year, month, dayOfMonth ->
                                                    val newCal = Calendar.getInstance().apply {
                                                        clear()
                                                        set(year, month, dayOfMonth)
                                                    }
                                                    birthDate = newCal.timeInMillis
                                                },
                                                calendar.get(Calendar.YEAR),
                                                calendar.get(Calendar.MONTH),
                                                calendar.get(Calendar.DAY_OF_MONTH)
                                            ).apply {
                                                datePicker.maxDate = System.currentTimeMillis()
                                            }.show()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 20.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Cake,
                                            contentDescription = "Torta",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = birthDate?.let { dateFormat.format(Date(it)) } ?: "Scegli la data",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Text(
                                        text = ageInMonths?.let { "Età in mesi: $it" } ?: "Seleziona la data di nascita",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        2 -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "È un maschietto o una femminuccia?",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Serve per le curve di crescita WHO",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(28.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    // Male Card
                                    val isMaleSelected = isMale
                                    Card(
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isMaleSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                        ),
                                        border = BorderStroke(
                                            width = if (isMaleSelected) 2.5.dp else 1.dp,
                                            color = if (isMaleSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { isMale = true }
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 28.dp)
                                        ) {
                                            Text(text = "👦", fontSize = 48.sp)
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = "Maschietto",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isMaleSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    // Female Card
                                    val isFemaleSelected = !isMale
                                    Card(
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isFemaleSelected) Color(0xFFFFECEF) else MaterialTheme.colorScheme.surface
                                        ),
                                        border = BorderStroke(
                                            width = if (isFemaleSelected) 2.5.dp else 1.dp,
                                            color = if (isFemaleSelected) Color(0xFFFF4081) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { isMale = false }
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 28.dp)
                                        ) {
                                            Text(text = "👧", fontSize = 48.sp)
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = "Femminuccia",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isFemaleSelected) Color(0xFFC2185B) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        3 -> {
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                Text("Tipo di alimentazione", style = MaterialTheme.typography.titleLarge)
                                listOf(
                                    "BREAST" to "Latte materno",
                                    "FORMULA" to "Latte artificiale",
                                    "MIXED" to "Latte materno e artificiale",
                                    "SOLIDS" to "Svezzamento avviato"
                                ).forEach { (value, label) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth()
                                            .testTag("onboarding_feeding_$value")
                                            .clickable(enabled = !saving) { feedingType = value },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = feedingType == value, onClick = null, modifier = Modifier.size(48.dp))
                                        Text(label)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Action Button
            if (saveError && currentStep == 3) {
                Text(
                    stringResource(R.string.profile_save_unconfirmed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Button(
                onClick = {
                    when {
                        currentStep == 0 && babyName.isBlank() ->
                            Toast.makeText(context, "Inserisci un nome", Toast.LENGTH_SHORT).show()
                        currentStep == 1 && birthDate == null ->
                            Toast.makeText(context, "Seleziona la data di nascita", Toast.LENGTH_SHORT).show()
                        currentStep < 3 -> currentStep++
                        else -> {
                            val date = birthDate
                            val feeding = feedingType
                            if (date != null && feeding != null) {
                                onComplete(babyName.trim(), date, isMale, feeding)
                            }
                        }
                    }
                },
                enabled = !saving && (currentStep < 3 || feedingType != null),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("onboarding_continue_button")
            ) {
                Text(
                    text = if (saving) stringResource(R.string.profile_saving) else if (currentStep < 3) "Continua" else "Iniziamo! ✨",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Back button
            if (currentStep > 0) {
                TextButton(
                    onClick = { currentStep-- },
                    enabled = !saving,
                    modifier = Modifier.testTag("onboarding_back_button")
                ) {
                    Text(
                        text = "Indietro",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(48.dp)) // Equal spacing spacer
            }

            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
