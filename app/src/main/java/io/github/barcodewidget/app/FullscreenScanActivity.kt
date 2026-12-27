package io.github.barcodewidget.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.barcodewidget.app.barcode.BarcodeBitmapHelper
import io.github.barcodewidget.app.data.BarcodeRepository
import io.github.barcodewidget.app.model.BarcodeItem
import io.github.barcodewidget.app.model.BarcodeType
import io.github.barcodewidget.app.model.FourthBtnMode
import io.github.barcodewidget.app.widget.BarcodeAppWidgetProvider

class FullscreenScanActivity : ComponentActivity() {

    private lateinit var repo: BarcodeRepository
    private var launchedFromWidget: Boolean = true
    private var currentInitialId by mutableStateOf<String?>(null)
    private var allItemsState by mutableStateOf<List<BarcodeItem>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = BarcodeRepository(this)

        // Automatically maximize brightness while displaying the barcode (restores when closed)
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        }

        applyLaunchIntent(intent)

        setContent {
            Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
                FullscreenScanContent(
                    allItems = allItemsState,
                    initialId = currentInitialId,
                    onSelect = { item ->
                        val prefs = repo.getPrefs()
                        repo.savePrefs(prefs.copy(activeBarcodeId = item.id))
                        BarcodeAppWidgetProvider.refreshAll(this)
                    },
                    onClose = { closeAndReturnHome() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLaunchIntent(intent)
    }

    private fun applyLaunchIntent(launchIntent: Intent) {
        val allItems = repo.getBarcodes()
        allItemsState = allItems
        launchedFromWidget = launchIntent.getBooleanExtra(EXTRA_FROM_WIDGET, true)
        currentInitialId = launchIntent.getStringExtra(EXTRA_BARCODE_ID)
            ?: repo.getActiveBarcode()?.id
            ?: allItems.firstOrNull()?.id
    }

    private fun closeAndReturnHome() {
        val prefs = repo.getPrefs()
        if (prefs.autoReturnPage1 && prefs.fourthBtnMode == FourthBtnMode.PAGE && prefs.currentPage == 2) {
            val p1First = repo.getPinnedPageItems(1, prefs.fourthBtnMode).firstOrNull()?.id
            repo.savePrefs(prefs.copy(currentPage = 1, activeBarcodeId = p1First ?: prefs.activeBarcodeId))
            BarcodeAppWidgetProvider.refreshAll(this)
        }

        if (!launchedFromWidget) {
            // Explicitly return to the device Home Screen even when opened from inside MainActivity
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
        }
        finishAndRemoveTask()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        closeAndReturnHome()
    }

    companion object {
        const val EXTRA_BARCODE_ID = "extra_barcode_id"
        const val EXTRA_FROM_WIDGET = "extra_from_widget"
    }
}

@Composable
private fun FullscreenScanContent(
    allItems: List<BarcodeItem>,
    initialId: String?,
    onSelect: (BarcodeItem) -> Unit,
    onClose: () -> Unit
) {
    var activeId by remember(initialId) { mutableStateOf(initialId) }
    val active = allItems.firstOrNull { it.id == activeId } ?: allItems.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .systemBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (active == null) {
            Text("目前沒有可顯示的條碼", color = Color.Black, fontSize = 16.sp)
        } else {
            val accent = Color(BarcodeBitmapHelper.parseColorSafe(active.colorHex))
            val bmp = remember(active.id, active.format, active.code) {
                if (active.format == BarcodeType.QR) {
                    BarcodeBitmapHelper.createBarcodeBitmap(active.format, active.code, 680, 680)
                } else {
                    BarcodeBitmapHelper.createBarcodeBitmap(active.format, active.code, 980, 320)
                }
            }

            // Top header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = active.label,
                        color = Color(0xFF111827),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFF3F4F6))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = active.format.displayName,
                            color = Color(0xFF374151),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFFF3F4F6))
                        .clickable { onClose() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("關閉", color = Color(0xFF111827), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Center enlarged barcode
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFFFFFBEB))
                        .border(1.dp, Color(0xFFFDE68A), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_banana_sun),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        colorFilter = ColorFilter.tint(Color(0xFFB45309))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "螢幕亮度已自動調至 100%",
                        color = Color(0xFF92400E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = active.code,
                                modifier = if (active.format == BarcodeType.QR) {
                                    Modifier.size(250.dp)
                                } else {
                                    Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                },
                                contentScale = ContentScale.Fit
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = active.code,
                            color = Color(0xFF030712),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Quick switch chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allItems.forEach { item ->
                        val isCur = item.id == active.id
                        val c = Color(BarcodeBitmapHelper.parseColorSafe(item.colorHex))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isCur) c else Color(0xFFF3F4F6))
                                .border(
                                    width = 1.dp,
                                    color = if (isCur) c else Color(0xFFD1D5DB),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .clickable {
                                    activeId = item.id
                                    onSelect(item)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = item.label,
                                color = if (isCur) Color.White else Color(0xFF1F2937),
                                fontSize = 13.sp,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Bottom close button
        Button(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827))
        ) {
            Text(
                text = "關閉並返回桌面",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
