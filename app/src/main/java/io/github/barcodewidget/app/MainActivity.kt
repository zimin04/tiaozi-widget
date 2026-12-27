package io.github.barcodewidget.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import io.github.barcodewidget.app.barcode.BarcodeBitmapHelper
import io.github.barcodewidget.app.barcode.BarcodeCoreCodec
import io.github.barcodewidget.app.barcode.DecodedBarcodeResult
import io.github.barcodewidget.app.data.BarcodeRepository
import io.github.barcodewidget.app.model.AccentPalette
import io.github.barcodewidget.app.model.BarcodeItem
import io.github.barcodewidget.app.model.BarcodeType
import io.github.barcodewidget.app.model.FourthBtnMode
import io.github.barcodewidget.app.model.LayoutMode
import io.github.barcodewidget.app.model.WidgetPrefs
import io.github.barcodewidget.app.ui.CameraScannerScreen
import io.github.barcodewidget.app.widget.BarcodeAppWidgetProvider
import java.util.UUID

private val Emerald = Color(0xFF10B981)
private val SurfaceBg = Color(0xFF0F1115)
private val CardBg = Color(0xFF181B22)
private val BorderColor = Color(0xFF2A2F3A)
private val TextMuted = Color(0xFF9CA3AF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = BarcodeRepository(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Emerald,
                    background = SurfaceBg,
                    surface = CardBg,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = SurfaceBg) {
                    BarcodeManagerApp(
                        repo = repo,
                        onOpenFullscreen = { item ->
                            startActivity(
                                Intent(this, FullscreenScanActivity::class.java).apply {
                                    putExtra(FullscreenScanActivity.EXTRA_BARCODE_ID, item.id)
                                    putExtra(FullscreenScanActivity.EXTRA_FROM_WIDGET, false)
                                }
                            )
                        },
                        onWidgetsChanged = {
                            BarcodeAppWidgetProvider.refreshAll(this)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BarcodeManagerApp(
    repo: BarcodeRepository,
    onOpenFullscreen: (BarcodeItem) -> Unit,
    onWidgetsChanged: () -> Unit
) {
    val context = LocalContext.current
    var barcodes by remember { mutableStateOf(repo.getBarcodes()) }
    var prefs by remember { mutableStateOf(repo.getPrefs()) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = cards, 1 = prefs
    var editingItem by remember { mutableStateOf<BarcodeItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    // Pending recognized barcode returned from Camera/Photo Picker
    var showCameraScanner by remember { mutableStateOf(false) }
    var recognizedResult by remember { mutableStateOf<DecodedBarcodeResult?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showCameraScanner = true
        } else {
            Toast.makeText(context, "未授予相機權限，可改用「載入圖片辨識」", Toast.LENGTH_SHORT).show()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val decoded = BarcodeBitmapHelper.decodeFromUri(context, uri)
            if (decoded != null) {
                recognizedResult = decoded
                Toast.makeText(context, "已辨識 ${decoded.format.displayName}", Toast.LENGTH_SHORT).show()
                if (!showAddDialog) {
                    editingItem = null
                    showAddDialog = true
                }
            } else {
                Toast.makeText(context, "圖片中未偵測到清晰條碼，請裁切或換一張截圖", Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(repo.exportBackupJson().toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "已匯出備份檔案", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "匯出失敗，請重試", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                } ?: ""
                repo.importBackupJson(text).onSuccess { count ->
                    barcodes = repo.getBarcodes()
                    prefs = repo.getPrefs()
                    onWidgetsChanged()
                    Toast.makeText(context, "已匯入 $count 張條碼", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, "匯入失敗：${err.message}", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "無法讀取此檔案", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun updateBarcodes(newList: List<BarcodeItem>) {
        barcodes = newList
        repo.saveBarcodes(newList)
        onWidgetsChanged()
    }

    fun updatePrefs(newPrefs: WidgetPrefs) {
        prefs = newPrefs
        repo.savePrefs(newPrefs)
        onWidgetsChanged()
    }

    if (showCameraScanner) {
        CameraScannerScreen(
            onResult = { res ->
                showCameraScanner = false
                recognizedResult = res
                if (!showAddDialog) {
                    editingItem = null
                    showAddDialog = true
                }
                Toast.makeText(context, "已掃描 ${res.format.displayName}", Toast.LENGTH_SHORT).show()
            },
            onCancel = { showCameraScanner = false }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceBg)
            .systemBarsPadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground_img),
                    contentDescription = null,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "條子",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "100% 離線 · 零網路權限 · v${BuildConfig.VERSION_NAME}",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
            Button(
                onClick = {
                    editingItem = null
                    recognizedResult = null
                    showAddDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Emerald),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("+ 新增", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Sub-tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TabPill(
                text = "條碼與排序",
                selected = activeTab == 0,
                modifier = Modifier.weight(1f),
                onClick = { activeTab = 0 }
            )
            TabPill(
                text = "外觀、按鍵與備份",
                selected = activeTab == 1,
                modifier = Modifier.weight(1f),
                onClick = { activeTab = 1 }
            )
        }

        Spacer(Modifier.height(10.dp))

        // Main Scroll Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeTab == 0) {
                CardsTabContent(
                    barcodes = barcodes,
                    prefs = prefs,
                    maxSlots = repo.maxPinnedSlots(prefs.fourthBtnMode),
                    onQuickPickImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onQuickScanCamera = {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) showCameraScanner = true
                        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onPreview = onOpenFullscreen,
                    onTogglePin = { item ->
                        val maxSlots = repo.maxPinnedSlots(prefs.fourthBtnMode)
                        val pinnedNow = barcodes.count { it.pinned }
                        if (!item.pinned && pinnedNow >= maxSlots) {
                            Toast.makeText(
                                context,
                                "目前模式上限 $maxSlots 顆，請先取消其他釘選或改為翻頁模式",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            updateBarcodes(barcodes.map {
                                if (it.id == item.id) it.copy(pinned = !it.pinned) else it
                            })
                        }
                    },
                    onMove = { idx, delta ->
                        val target = idx + delta
                        if (target in barcodes.indices) {
                            val mutable = barcodes.toMutableList()
                            val tmp = mutable[idx]
                            mutable[idx] = mutable[target]
                            mutable[target] = tmp
                            updateBarcodes(mutable)
                        }
                    },
                    onEdit = { item ->
                        editingItem = item
                        recognizedResult = null
                        showAddDialog = true
                    },
                    onDelete = { item ->
                        if (barcodes.size <= 1) {
                            Toast.makeText(context, "至少需保留 1 張條碼", Toast.LENGTH_SHORT).show()
                        } else {
                            updateBarcodes(barcodes.filterNot { it.id == item.id })
                            Toast.makeText(context, "已刪除「${item.label}」", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            } else {
                PreferencesTabContent(
                    prefs = prefs,
                    onPrefsChange = ::updatePrefs,
                    onExportBackup = { exportLauncher.launch("tiaozi-backup.json") },
                    onImportBackup = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    onOpenBatterySettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    onOpenReleasePage = { url ->
                        try {
                            val target = url.trim().ifEmpty { WidgetPrefs.DEFAULT_RELEASE_URL }
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                        } catch (_: Exception) {
                            Toast.makeText(context, "網址格式不正確", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAddDialog) {
        BarcodeEditorDialog(
            initial = editingItem,
            recognizedResult = recognizedResult,
            canDefaultPin = barcodes.count { it.pinned } < repo.maxPinnedSlots(prefs.fourthBtnMode),
            onConsumeRecognized = { recognizedResult = null },
            onPickImage = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onScanCamera = {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) showCameraScanner = true
                else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onDismiss = {
                showAddDialog = false
                editingItem = null
                recognizedResult = null
            },
            onSave = { label, format, code, colorHex, wantsPin ->
                val maxSlots = repo.maxPinnedSlots(prefs.fourthBtnMode)
                val otherPinned = barcodes.count { it.pinned && it.id != editingItem?.id }
                val finalPin = if (wantsPin && otherPinned >= maxSlots) {
                    Toast.makeText(context, "已儲存，但已滿 $maxSlots 顆釘選上限", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    wantsPin
                }

                if (editingItem == null) {
                    val newItem = BarcodeItem(
                        id = UUID.randomUUID().toString(),
                        label = label,
                        format = format,
                        code = code,
                        colorHex = colorHex,
                        pinned = finalPin
                    )
                    updateBarcodes(barcodes + newItem)
                    if (finalPin) updatePrefs(prefs.copy(activeBarcodeId = newItem.id))
                } else {
                    val updated = editingItem!!.copy(
                        label = label,
                        format = format,
                        code = code,
                        colorHex = colorHex,
                        pinned = finalPin
                    )
                    updateBarcodes(barcodes.map { if (it.id == updated.id) updated else it })
                }
                showAddDialog = false
                editingItem = null
                recognizedResult = null
            }
        )
    }
}

@Composable
private fun TabPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Emerald else CardBg)
            .border(1.dp, if (selected) Emerald else BorderColor, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else TextMuted,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun CardsTabContent(
    barcodes: List<BarcodeItem>,
    prefs: WidgetPrefs,
    maxSlots: Int,
    onQuickPickImage: () -> Unit,
    onQuickScanCamera: () -> Unit,
    onPreview: (BarcodeItem) -> Unit,
    onTogglePin: (BarcodeItem) -> Unit,
    onMove: (Int, Int) -> Unit,
    onEdit: (BarcodeItem) -> Unit,
    onDelete: (BarcodeItem) -> Unit
) {
    val pinnedCount = barcodes.count { it.pinned }

    // Quick recognition row
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickActionChip(
            iconRes = R.drawable.ic_banana_gallery,
            text = "載入圖片辨識",
            bg = Color(0xFF1E2440),
            border = Color(0xFF4F46E5),
            modifier = Modifier.weight(1f),
            onClick = onQuickPickImage
        )
        QuickActionChip(
            iconRes = R.drawable.ic_banana_camera,
            text = "拍照掃描辨識",
            bg = Color(0xFF112C25),
            border = Emerald,
            modifier = Modifier.weight(1f),
            onClick = onQuickScanCamera
        )
    }

    // Slot summary card
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardBg)
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (prefs.fourthBtnMode == FourthBtnMode.PAGE) {
                "翻頁模式：前 3 張第 1 頁、後 3 張第 2 頁"
            } else {
                "單頁模式：前 3 張顯示於桌面小工具"
            },
            color = TextMuted,
            fontSize = 12.sp
        )
        Text(
            text = "${minOf(pinnedCount, maxSlots)} / $maxSlots",
            color = if (pinnedCount > maxSlots) Color(0xFFF59E0B) else Emerald,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }

    var pinCounter = 0
    barcodes.forEachIndexed { idx, item ->
        val slotLabel: String
        val inRange: Boolean
        if (item.pinned) {
            slotLabel = if (prefs.fourthBtnMode == FourthBtnMode.SETTINGS) {
                if (pinCounter < 3) "按鍵 ${pinCounter + 1}" else "候補"
            } else {
                when {
                    pinCounter < 3 -> "第 1 頁 · 按鍵 ${pinCounter + 1}"
                    pinCounter < 6 -> "第 2 頁 · 按鍵 ${pinCounter - 2}"
                    else -> "超出雙頁"
                }
            }
            inRange = pinCounter < maxSlots
            pinCounter++
        } else {
            slotLabel = "未釘選"
            inRange = false
        }

        val accent = Color(BarcodeBitmapHelper.parseColorSafe(item.colorHex))
        Card(
            colors = CardDefaults.cardColors(containerColor = CardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, if (inRange) Color(0xFF374151) else BorderColor, RoundedCornerShape(16.dp))
                .clickable { onPreview(item) }
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.label,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = item.format.displayName,
                                    color = Color(0xFFD1D5DB),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xFF262B36))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = slotLabel,
                                    color = when {
                                        inRange -> Color(0xFF6EE7B7)
                                        item.pinned -> Color(0xFFFCD34D)
                                        else -> TextMuted
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = item.code,
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (item.pinned) Color(0xFF064E3B) else Color(0xFF262B36))
                            .border(
                                1.dp,
                                if (item.pinned) Emerald else BorderColor,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onTogglePin(item) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_banana_pin),
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            colorFilter = ColorFilter.tint(if (item.pinned) Color.White else TextMuted)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (item.pinned) "已釘選" else "釘選",
                            color = if (item.pinned) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallBtn("上移", enabled = idx > 0) { onMove(idx, -1) }
                        SmallBtn("下移", enabled = idx < barcodes.lastIndex) { onMove(idx, 1) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallBtn("全螢幕", enabled = true) { onPreview(item) }
                        SmallBtn("編輯", enabled = true) { onEdit(item) }
                        SmallBtn("刪除", enabled = true, isDanger = true) { onDelete(item) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    iconRes: Int,
    text: String,
    bg: Color,
    border: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 11.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(Color.White)
        )
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SmallBtn(
    text: String,
    enabled: Boolean,
    isDanger: Boolean = false,
    onClick: () -> Unit
) {
    val bg = if (isDanger) Color(0xFF3F1D26) else Color(0xFF262B36)
    val fg = when {
        !enabled -> Color(0xFF6B7280)
        isDanger -> Color(0xFFFDA4AF)
        else -> Color(0xFFE5E7EB)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PreferencesTabContent(
    prefs: WidgetPrefs,
    onPrefsChange: (WidgetPrefs) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenReleasePage: (String) -> Unit
) {
    var releaseUrlInput by remember(prefs.releaseUrl) { mutableStateOf(prefs.releaseUrl) }

    // 4th button mode
    SectionCard(title = "第 4 顆按鍵功能模式") {
        ModeOptionRow(
            iconRes = R.drawable.ic_banana_gear,
            title = "直接進設定（單頁 3 條碼）",
            desc = "按鍵 1–3 為條碼，按鍵 4 直接進入本設定頁。",
            selected = prefs.fourthBtnMode == FourthBtnMode.SETTINGS,
            onClick = { onPrefsChange(prefs.copy(fourthBtnMode = FourthBtnMode.SETTINGS, currentPage = 1)) }
        )
        Spacer(Modifier.height(8.dp))
        ModeOptionRow(
            iconRes = R.drawable.ic_banana_flip,
            title = "翻頁模式（雙頁共 6 條碼）",
            desc = "第 1 頁按鍵 4 為「翻頁」；第 2 頁再放 3 個條碼，按鍵 4 固定為「設定」。",
            selected = prefs.fourthBtnMode == FourthBtnMode.PAGE,
            onClick = { onPrefsChange(prefs.copy(fourthBtnMode = FourthBtnMode.PAGE)) }
        )
    }

    // Layout orientation
    SectionCard(title = "小工具按鍵排佈方式") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                LayoutMode.BOTTOM to "上碼下鍵",
                LayoutMode.SIDE to "左碼右鍵",
                LayoutMode.AUTO to "QR 自動"
            ).forEach { (mode, title) ->
                TabPill(
                    text = title,
                    selected = prefs.layoutMode == mode,
                    modifier = Modifier.weight(1f),
                    onClick = { onPrefsChange(prefs.copy(layoutMode = mode)) }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "選「QR 自動」時，顯示一維條碼為上碼下鍵，切到 QR Code 自動改為左碼右鍵。",
            color = TextMuted,
            fontSize = 11.sp
        )
    }

    // Background color & opacity
    SectionCard(title = "小工具背景色與透明設定") {
        val presets = listOf(
            "全透明" to ("#171717" to 0),
            "霧黑" to ("#171717" to 88),
            "深藍" to ("#0F172A" to 85),
            "森林" to ("#064E3B" to 78),
            "毛白" to ("#F8FAFC" to 85)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { (name, pair) ->
                val (hex, opacity) = pair
                val isSelected = prefs.bgOpacity == opacity && (opacity == 0 || prefs.bgColorHex.equals(hex, true))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Color(0xFF064E3B) else Color(0xFF262B36))
                        .border(1.dp, if (isSelected) Emerald else BorderColor, RoundedCornerShape(10.dp))
                        .clickable { onPrefsChange(prefs.copy(bgColorHex = hex, bgOpacity = opacity)) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(name, color = Color.White, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("不透明度", color = TextMuted, fontSize = 12.sp)
            Text(
                text = if (prefs.bgOpacity == 0) "全透明（無外框）" else "${prefs.bgOpacity}%",
                color = Emerald,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = prefs.bgOpacity.toFloat(),
            onValueChange = { onPrefsChange(prefs.copy(bgOpacity = it.toInt())) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(thumbColor = Emerald, activeTrackColor = Emerald)
        )

        var hexInput by remember(prefs.bgColorHex) { mutableStateOf(prefs.bgColorHex) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = hexInput,
                onValueChange = { v ->
                    hexInput = v.uppercase().take(7)
                    if (Regex("^#[0-9A-F]{6}$").matches(hexInput)) {
                        onPrefsChange(prefs.copy(bgColorHex = hexInput))
                    }
                },
                label = { Text("自訂色碼 (如 #171717)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(BarcodeBitmapHelper.parseColorSafe(prefs.bgColorHex, android.graphics.Color.DKGRAY)))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            )
        }
    }

    // Display switches
    SectionCard(title = "操作偏好") {
        SwitchRow("條碼下方顯示文字代碼", prefs.showCodeText) {
            onPrefsChange(prefs.copy(showCodeText = it))
        }
        SwitchRow("全螢幕掃碼關閉後自動回第 1 頁", prefs.autoReturnPage1) {
            onPrefsChange(prefs.copy(autoReturnPage1 = it))
        }
    }

    // Backup & Maintenance
    SectionCard(title = "資料備份與系統設定") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Text("匯出 JSON", color = Color.White, fontSize = 12.sp)
            }
            OutlinedButton(onClick = onImportBackup, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Text("匯入 JSON", color = Color.White, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenBatterySettings,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("電池設定（小工具不更新時改為無限制）", color = Color.White, fontSize = 12.sp)
        }
    }

    // Manual update check via browser (keeps zero INTERNET permission!)
    SectionCard(title = "版本更新（GitHub Releases）") {
        Text(
            text = "本應用維持零網路權限，點擊下方按鈕會以瀏覽器開啟 Releases 頁面檢查新版。",
            color = TextMuted,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = releaseUrlInput,
            onValueChange = {
                releaseUrlInput = it
                onPrefsChange(prefs.copy(releaseUrl = it))
            },
            label = { Text("GitHub Releases 網址", fontSize = 11.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onOpenReleasePage(releaseUrlInput) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
        ) {
            Text("開啟瀏覽器檢查版本更新", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ModeOptionRow(
    iconRes: Int,
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF064E3B).copy(alpha = 0.45f) else Color(0xFF222630))
            .border(1.dp, if (selected) Emerald else BorderColor, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            colorFilter = ColorFilter.tint(if (selected) Emerald else TextMuted)
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(desc, color = TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color(0xFFE5E7EB), fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Emerald)
        )
    }
}

@Composable
private fun BarcodeEditorDialog(
    initial: BarcodeItem?,
    recognizedResult: DecodedBarcodeResult?,
    canDefaultPin: Boolean,
    onConsumeRecognized: () -> Unit,
    onPickImage: () -> Unit,
    onScanCamera: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, BarcodeType, String, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var format by remember { mutableStateOf(initial?.format ?: BarcodeType.CODE128) }
    var code by remember { mutableStateOf(initial?.code ?: "") }
    var colorHex by remember { mutableStateOf(initial?.colorHex ?: AccentPalette.colors.first().first) }
    var pinned by remember { mutableStateOf(initial?.pinned ?: canDefaultPin) }

    if (recognizedResult != null) {
        format = recognizedResult.format
        code = recognizedResult.code
        onConsumeRecognized()
    }

    val normResult = remember(format, code) { BarcodeCoreCodec.normalize(format, code) }
    val previewBmp = remember(format, code) {
        if (code.isBlank()) null
        else BarcodeBitmapHelper.createBarcodeBitmap(
            format,
            code,
            if (format == BarcodeType.QR) 300 else 640,
            if (format == BarcodeType.QR) 300 else 180
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceBg),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(1.dp, BorderColor, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initial == null) "新增條碼" else "編輯條碼",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = TextMuted)
                    }
                }

                // Image & camera recognition actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionChip(
                        iconRes = R.drawable.ic_banana_gallery,
                        text = "載入圖片辨識",
                        bg = Color(0xFF1E2440),
                        border = Color(0xFF4F46E5),
                        modifier = Modifier.weight(1f),
                        onClick = onPickImage
                    )
                    QuickActionChip(
                        iconRes = R.drawable.ic_banana_camera,
                        text = "拍照掃描辨識",
                        bg = Color(0xFF112C25),
                        border = Emerald,
                        modifier = Modifier.weight(1f),
                        onClick = onScanCamera
                    )
                }

                // Quick presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("發票載具", BarcodeType.CODE39, "/AB123+4"),
                        Triple("超商會員", BarcodeType.CODE128, "219800123456"),
                        Triple("13碼會員", BarcodeType.EAN13, "471001234567"),
                        Triple("會員QR", BarcodeType.QR, "https://example.tw/member")
                    ).forEach { (pLabel, pFmt, pCode) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(CardBg)
                                .border(1.dp, BorderColor, RoundedCornerShape(8.dp))
                                .clickable {
                                    if (label.isBlank()) label = pLabel
                                    format = pFmt
                                    code = pCode
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(pLabel, color = Color(0xFFD1D5DB), fontSize = 11.sp)
                        }
                    }
                }

                // Live pure-white preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBmp != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                bitmap = previewBmp.asImageBitmap(),
                                contentDescription = null,
                                modifier = if (format == BarcodeType.QR) {
                                    Modifier.size(72.dp)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                },
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = normResult.getOrNull()?.code ?: code,
                                color = Color.Black,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = normResult.exceptionOrNull()?.message ?: "輸入或辨識條碼以預覽",
                            color = Color(0xFF6B7280),
                            fontSize = 12.sp
                        )
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(10) },
                    label = { Text("按鈕名稱（建議 2～4 字）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Format chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BarcodeType.entries.forEach { t ->
                        TabPill(
                            text = t.displayName,
                            selected = format == t,
                            modifier = Modifier.weight(1f),
                            onClick = { format = t }
                        )
                    }
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { raw ->
                        code = if (format == BarcodeType.CODE39) raw.uppercase() else raw
                    },
                    label = { Text("條碼內容") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                normResult.getOrNull()?.warning?.let { warn ->
                    Text(warn, color = Color(0xFFFCD34D), fontSize = 11.sp)
                }

                // Accent color swatches
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("按鍵顏色", color = TextMuted, fontSize = 12.sp)
                    AccentPalette.colors.forEach { (hex, _) ->
                        val isSel = colorHex.equals(hex, true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(BarcodeBitmapHelper.parseColorSafe(hex)))
                                .border(
                                    width = if (isSel) 2.5.dp else 0.dp,
                                    color = if (isSel) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }

                SwitchRow("釘選至桌面小工具槽位", pinned) { pinned = it }

                Button(
                    onClick = {
                        val finalLabel = label.trim()
                        if (finalLabel.isEmpty()) {
                            Toast.makeText(context, "請輸入按鈕名稱", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val normalized = normResult.getOrElse {
                            Toast.makeText(context, it.message ?: "條碼格式不正確", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onSave(finalLabel, format, normalized.code, colorHex, pinned)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald)
                ) {
                    Text("儲存並同步小工具", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
