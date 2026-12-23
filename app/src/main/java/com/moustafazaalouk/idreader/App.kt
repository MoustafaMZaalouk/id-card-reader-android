package com.moustafazaalouk.idreader

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private data class SideData(
    val fields: Map<String, FieldExtractor.Field> = emptyMap(),
    val raw: String = "",
    val quality: Int = 0,
    val scanned: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdReaderApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { OcrEngine(context) }

    var numberText by remember { mutableStateOf("") }
    var front by remember { mutableStateOf(SideData()) }
    var back by remember { mutableStateOf(SideData()) }
    var pendingSide by remember { mutableStateOf("front") }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { engine.close() }
    }

    fun captureUri(): Uri {
        val dir = File(context.cacheDir, "captures")
        if (!dir.exists()) dir.mkdirs()
        val file = File.createTempFile("card-", ".jpg", dir)
        return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    }

    fun handle(uri: Uri, side: String) {
        scope.launch {
            problem = null
            busy = context.getString(R.string.working)
            val bitmap = withContext(Dispatchers.IO) { loadBitmap(context, uri) }
            if (bitmap == null) {
                busy = null
                problem = context.getString(R.string.error_image)
                return@launch
            }
            val prepared = withContext(Dispatchers.Default) {
                val scaled = Preprocess.loadScaled(bitmap)
                // Which way up is it? Matched from the card's printed layout, not
                // from OCR: Arabic read upside down still looks like Arabic.
                val upright = Preprocess.upright(scaled, side)
                Preprocess.forOcr(upright)
            }
            val ready = withContext(Dispatchers.Default) { engine.ensureReady() }
            if (!ready) {
                busy = null
                problem = context.getString(R.string.error_ocr)
                return@launch
            }
            val result = withContext(Dispatchers.Default) { engine.recognize(prepared) }
            val keys = if (side == "front") FieldExtractor.FRONT_KEYS else FieldExtractor.BACK_KEYS
            val fields = FieldExtractor.extract(result.lines, keys).toMutableMap()
            // Positional pass wins over the label pass: real cards print no labels.
            SlotExtractor.extract(result.words, side, prepared.width, prepared.height).forEach { (key, hit) ->
                fields[key] = FieldExtractor.Field(key, hit.value, FieldExtractor.Status.READ)
            }
            val data = SideData(fields, result.text, result.confidence, true)
            if (side == "front") front = data else back = data
            if (numberText.isBlank()) {
                // Dedicated pass first: the general read drops the 14-digit number.
                val fromBand = withContext(Dispatchers.Default) { NumberBand.scan(engine, prepared) }
                if (fromBand != null) {
                    numberText = fromBand
                } else {
                    IdNumber.findCandidates(result.text).firstOrNull()?.let { numberText = it }
                }
            }
            busy = null
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingUri
        if (ok && uri != null) handle(uri, pendingSide)
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handle(uri, pendingSide)
    }

    fun startCamera(side: String) {
        pendingSide = side
        val uri = captureUri()
        pendingUri = uri
        takePicture.launch(uri)
    }

    fun startGallery(side: String) {
        pendingSide = side
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    Scaffold(
        containerColor = Graphite,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.tagline),
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { shareResult(context, numberText, front, back) }) {
                        Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.export))
                    }
                    IconButton(onClick = {
                        numberText = ""
                        front = SideData()
                        back = SideData()
                    }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.clear))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Graphite,
                    titleContentColor = Ink,
                    actionIconContentColor = Muted
                )
            )
        }
    ) { inner ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                NumberCard(numberText) { numberText = it }

                ScanCard(
                    title = stringResource(R.string.section_front),
                    data = front,
                    onCamera = { startCamera("front") },
                    onGallery = { startGallery("front") },
                    onFieldChange = { key, value ->
                        val existing = front.fields[key] ?: return@ScanCard
                        front = front.copy(
                            fields = front.fields + (key to existing.copy(
                                value = value,
                                status = FieldExtractor.Status.READ
                            ))
                        )
                    }
                )

                ScanCard(
                    title = stringResource(R.string.section_back),
                    data = back,
                    onCamera = { startCamera("back") },
                    onGallery = { startGallery("back") },
                    onFieldChange = { key, value ->
                        val existing = back.fields[key] ?: return@ScanCard
                        back = back.copy(
                            fields = back.fields + (key to existing.copy(
                                value = value,
                                status = FieldExtractor.Status.READ
                            ))
                        )
                    }
                )

                problem?.let {
                    Text(it, color = Danger, style = MaterialTheme.typography.bodyMedium)
                }

                Text(
                    stringResource(R.string.privacy_line),
                    style = MaterialTheme.typography.labelSmall,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                )
            }

            busy?.let { message ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Graphite.copy(alpha = 0.86f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Teal)
                        Spacer(Modifier.height(14.dp))
                        Text(message, color = Ink, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.working_hint),
                            color = Muted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberCard(numberText: String, onNumberChange: (String) -> Unit) {
    val parsed = remember(numberText) { IdNumber.parse(numberText) }

    Card(colors = CardDefaults.cardColors(containerColor = Surface1), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.section_number), style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = numberText,
                onValueChange = onNumberChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("٢٩٥٠٣٠٨٢٩٠٤٢٢١", color = Muted) },
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Teal,
                    unfocusedBorderColor = Hairline,
                    focusedContainerColor = Surface2,
                    unfocusedContainerColor = Surface2,
                    focusedTextColor = Ink,
                    unfocusedTextColor = Ink
                )
            )

            if (numberText.isNotBlank()) {
                if (parsed.ok && !parsed.checksumMatches) {
                    // Right shape, wrong check digit: one digit is probably wrong.
                    Text(
                        stringResource(R.string.number_checksum_warn),
                        color = Warn,
                        style = MaterialTheme.typography.labelLarge
                    )
                } else if (parsed.ok) {
                    Text(
                        stringResource(R.string.number_valid),
                        color = Teal,
                        style = MaterialTheme.typography.labelLarge
                    )
                } else {
                    Text(
                        stringResource(R.string.number_invalid),
                        color = Danger,
                        style = MaterialTheme.typography.labelLarge
                    )
                    parsed.errors.forEach { error ->
                        Text(errorText(error), color = Danger, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                if (parsed.ok || parsed.birthDate != null) {
                    HorizontalDivider(color = Hairline, modifier = Modifier.padding(vertical = 4.dp))
                    DetailRow(stringResource(R.string.birth), parsed.birthDate ?: "—")
                    DetailRow(stringResource(R.string.age), parsed.age?.toString() ?: "—")
                    DetailRow(
                        stringResource(R.string.gender),
                        when (parsed.gender) {
                            "male" -> stringResource(R.string.male)
                            "female" -> stringResource(R.string.female)
                            else -> "—"
                        }
                    )
                    DetailRow(
                        stringResource(R.string.governorate),
                        parsed.governorate?.let { it.nameAr + " (" + it.code + ")" } ?: "—"
                    )
                    DetailRow(stringResource(R.string.serial), parsed.serial ?: "—")
                    DetailRow(stringResource(R.string.check_digit), parsed.checkDigit?.toString() ?: "—")
                    Text(
                        if (parsed.checksumMatches) stringResource(R.string.checksum_ok)
                        else stringResource(R.string.checksum_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (parsed.checksumMatches) Muted else Warn
                    )
                }
            }
        }
    }
}

@Composable
private fun errorText(error: IdNumber.Error): String = when (error.code) {
    IdNumber.ErrorCode.LENGTH -> stringResource(R.string.err_length, error.arg)
    IdNumber.ErrorCode.CENTURY -> stringResource(R.string.err_century)
    IdNumber.ErrorCode.DATE -> stringResource(R.string.err_date, error.arg)
    IdNumber.ErrorCode.FUTURE -> stringResource(R.string.err_future)
    IdNumber.ErrorCode.GOVERNORATE -> stringResource(R.string.err_governorate, error.arg)
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Ink)
    }
}

@Composable
private fun ScanCard(
    title: String,
    data: SideData,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onFieldChange: (String, String) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface1), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (data.scanned) {
                    Text(
                        stringResource(R.string.quality, data.quality),
                        style = MaterialTheme.typography.labelSmall,
                        color = Muted
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCamera, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.from_camera))
                }
                OutlinedButton(onClick = onGallery, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.from_gallery))
                }
            }

            if (!data.scanned) {
                Text(
                    stringResource(R.string.side_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted
                )
            } else {
                if (data.fields.isEmpty()) {
                    Text(
                        stringResource(R.string.side_no_fields),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Warn
                    )
                }
                data.fields.values.forEach { field ->
                    FieldRow(field) { newValue -> onFieldChange(field.key, newValue) }
                }
                RawText(data.raw)
            }
        }
    }
}

@Composable
private fun FieldRow(field: FieldExtractor.Field, onValueChange: (String) -> Unit) {
    val check = field.status == FieldExtractor.Status.CHECK
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(fieldLabel(field.key), style = MaterialTheme.typography.labelLarge, color = Muted)
            StatusChip(check)
        }
        OutlinedTextField(
            value = field.value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = if (check) Warn else Teal,
                unfocusedBorderColor = if (check) Warn else Hairline,
                focusedContainerColor = if (check) Warn.copy(alpha = 0.10f) else Surface2,
                unfocusedContainerColor = if (check) Warn.copy(alpha = 0.10f) else Surface2,
                focusedTextColor = Ink,
                unfocusedTextColor = Ink
            )
        )
    }
}

@Composable
private fun StatusChip(check: Boolean) {
    Box(
        Modifier
            .background(if (check) Warn else Surface2, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            stringResource(if (check) R.string.needs_check else R.string.read_ok),
            style = MaterialTheme.typography.labelSmall,
            color = if (check) Color(0xFF2A1E00) else Muted,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun RawText(raw: String) {
    var open by remember { mutableStateOf(false) }
    Column {
        TextButton(onClick = { open = !open }) {
            Text(
                stringResource(if (open) R.string.hide_raw else R.string.show_raw),
                style = MaterialTheme.typography.labelLarge,
                color = Teal
            )
        }
        if (open) {
            Text(
                raw,
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface2, RoundedCornerShape(10.dp))
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun fieldLabel(key: String): String = when (key) {
    "number" -> stringResource(R.string.field_number)
    "name" -> stringResource(R.string.field_name)
    "address" -> stringResource(R.string.field_address)
    "birthPlace" -> stringResource(R.string.field_birth_place)
    "gender" -> stringResource(R.string.field_gender)
    "religion" -> stringResource(R.string.field_religion)
    "marital" -> stringResource(R.string.field_marital)
    "job" -> stringResource(R.string.field_job)
    "employer" -> stringResource(R.string.field_employer)
    "spouse" -> stringResource(R.string.field_spouse)
    "issue" -> stringResource(R.string.field_issue)
    "issueDate" -> stringResource(R.string.field_issue_date)
    "expiry" -> stringResource(R.string.field_expiry)
    else -> key
}

private fun loadBitmap(context: Context, uri: Uri): Bitmap? = try {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream)
    }
} catch (e: Exception) {
    null
}

private fun shareResult(context: Context, number: String, front: SideData, back: SideData) {
    val json = JSONObject()
    json.put("number", number)
    val parsed = IdNumber.parse(number)
    json.put("structureValid", parsed.ok)
    json.put("birthDate", parsed.birthDate)
    json.put("age", parsed.age)
    json.put("gender", parsed.gender)
    json.put(
        "governorate",
        parsed.governorate?.let {
            JSONObject().put("code", it.code).put("ar", it.nameAr).put("en", it.nameEn)
        }
    )
    json.put("serial", parsed.serial)
    json.put("checkDigit", parsed.checkDigit)
    json.put("checksumMatchesCommonScheme", parsed.checksumMatches)

    val frontJson = JSONObject()
    front.fields.forEach { (key, field) -> frontJson.put(key, field.value) }
    val backJson = JSONObject()
    back.fields.forEach { (key, field) -> backJson.put(key, field.value) }
    json.put("front", frontJson)
    json.put("back", backJson)

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, json.toString(2))
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.export)))
}
