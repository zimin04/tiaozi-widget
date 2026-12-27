package io.github.barcodewidget.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import io.github.barcodewidget.app.FullscreenScanActivity
import io.github.barcodewidget.app.MainActivity
import io.github.barcodewidget.app.R
import io.github.barcodewidget.app.barcode.BarcodeBitmapHelper
import io.github.barcodewidget.app.data.BarcodeRepository
import io.github.barcodewidget.app.model.BarcodeType
import io.github.barcodewidget.app.model.FourthBtnMode
import io.github.barcodewidget.app.model.LayoutMode

class BarcodeAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val repo = BarcodeRepository(context)
        when (intent.action) {
            ACTION_SELECT_BARCODE -> {
                val selectedId = intent.getStringExtra(EXTRA_BARCODE_ID) ?: return
                val prefs = repo.getPrefs()
                // On Page 2, tapping the currently active button flips back to Page 1
                if (prefs.fourthBtnMode == FourthBtnMode.PAGE &&
                    prefs.currentPage == 2 &&
                    prefs.activeBarcodeId == selectedId
                ) {
                    val p1First = repo.getPinnedPageItems(1, prefs.fourthBtnMode).firstOrNull()?.id
                    repo.savePrefs(prefs.copy(currentPage = 1, activeBarcodeId = p1First ?: selectedId))
                } else {
                    repo.savePrefs(prefs.copy(activeBarcodeId = selectedId))
                }
                refreshAll(context)
            }

            ACTION_FLIP_PAGE -> {
                val prefs = repo.getPrefs()
                if (prefs.fourthBtnMode == FourthBtnMode.PAGE) {
                    val nextPage = if (prefs.currentPage == 1) 2 else 1
                    val pageItems = repo.getPinnedPageItems(nextPage, prefs.fourthBtnMode)
                    val newActive = if (pageItems.any { it.id == prefs.activeBarcodeId }) {
                        prefs.activeBarcodeId
                    } else {
                        pageItems.firstOrNull()?.id ?: prefs.activeBarcodeId
                    }
                    repo.savePrefs(prefs.copy(currentPage = nextPage, activeBarcodeId = newActive))
                    refreshAll(context)
                }
            }
        }
    }

    companion object {
        const val ACTION_SELECT_BARCODE = "io.github.barcodewidget.app.ACTION_SELECT_BARCODE"
        const val ACTION_FLIP_PAGE = "io.github.barcodewidget.app.ACTION_FLIP_PAGE"
        const val EXTRA_BARCODE_ID = "extra_barcode_id"

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, BarcodeAppWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                updateWidgets(context, manager, ids)
            }
        }

        private fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val repo = BarcodeRepository(context)
            val prefs = repo.getPrefs()
            val activeItem = repo.getActiveBarcode()
            val isSideLayout = when (prefs.layoutMode) {
                LayoutMode.SIDE -> true
                LayoutMode.BOTTOM -> false
                LayoutMode.AUTO -> activeItem?.format == BarcodeType.QR
            }

            val page = if (prefs.fourthBtnMode == FourthBtnMode.SETTINGS) 1 else prefs.currentPage
            val pageItems = repo.getPinnedPageItems(page, prefs.fourthBtnMode)

            val rawBgRgb = BarcodeBitmapHelper.parseColorSafe(prefs.bgColorHex, Color.parseColor("#171717"))
            val alphaInt = ((prefs.bgOpacity.coerceIn(0, 100) / 100f) * 255).toInt()
            val isTransparent = prefs.bgOpacity == 0
            val surfaceIsLight = !isTransparent && BarcodeBitmapHelper.isLightColor(rawBgRgb)

            val idleBgColor = if (surfaceIsLight) {
                Color.argb(215, 255, 255, 255)
            } else {
                Color.argb(205, 30, 32, 38)
            }
            val idleStrokeColor = if (surfaceIsLight) {
                Color.argb(42, 15, 23, 42)
            } else {
                Color.argb(55, 255, 255, 255)
            }
            val idleTextColor = if (surfaceIsLight) Color.parseColor("#111827") else Color.parseColor("#F5F5F5")
            val emptyTextColor = if (surfaceIsLight) Color.parseColor("#6B7280") else Color.parseColor("#9CA3AF")

            val barcodeBmp = activeItem?.let {
                if (it.format == BarcodeType.QR) {
                    BarcodeBitmapHelper.createBarcodeBitmap(it.format, it.code, 420, 420)
                } else {
                    BarcodeBitmapHelper.createBarcodeBitmap(it.format, it.code, 760, 220)
                }
            }

            val widgetBgBmp = if (isTransparent) {
                null
            } else {
                val fill = Color.argb(alphaInt, Color.red(rawBgRgb), Color.green(rawBgRgb), Color.blue(rawBgRgb))
                val stroke = if (BarcodeBitmapHelper.isLightColor(rawBgRgb)) {
                    Color.argb(45, 15, 23, 42)
                } else {
                    Color.argb(50, 255, 255, 255)
                }
                BarcodeBitmapHelper.createRoundedRectBitmap(
                    width = 640,
                    height = if (isSideLayout) 360 else 300,
                    radiusPx = 38f,
                    fillColor = fill,
                    strokeColor = stroke,
                    strokeWidthPx = 2f
                )
            }

            val inactiveBtnBmp = BarcodeBitmapHelper.createRoundedRectBitmap(
                width = 200,
                height = 88,
                radiusPx = 24f,
                fillColor = idleBgColor,
                strokeColor = idleStrokeColor,
                strokeWidthPx = 2f
            )

            val slotContainers = intArrayOf(R.id.btn_slot_1, R.id.btn_slot_2, R.id.btn_slot_3)
            val slotBgs = intArrayOf(R.id.img_btn_1_bg, R.id.img_btn_2_bg, R.id.img_btn_3_bg)
            val slotTexts = intArrayOf(R.id.tv_btn_1, R.id.tv_btn_2, R.id.tv_btn_3)

            for (appWidgetId in appWidgetIds) {
                val layoutRes = if (isSideLayout) R.layout.widget_barcode_side else R.layout.widget_barcode_bottom
                val views = RemoteViews(context.packageName, layoutRes)

                // Dynamic background (or fully transparent)
                if (widgetBgBmp != null) {
                    views.setViewVisibility(R.id.img_widget_bg, View.VISIBLE)
                    views.setImageViewBitmap(R.id.img_widget_bg, widgetBgBmp)
                } else {
                    views.setViewVisibility(R.id.img_widget_bg, View.GONE)
                }

                // Pure-white enlarged barcode card
                if (barcodeBmp != null && activeItem != null) {
                    views.setImageViewBitmap(R.id.img_barcode, barcodeBmp)
                    if (prefs.showCodeText) {
                        views.setViewVisibility(R.id.tv_barcode_code, View.VISIBLE)
                        views.setTextViewText(R.id.tv_barcode_code, activeItem.code)
                    } else {
                        views.setViewVisibility(R.id.tv_barcode_code, View.GONE)
                    }
                    val scanIntent = Intent(context, FullscreenScanActivity::class.java).apply {
                        putExtra(FullscreenScanActivity.EXTRA_BARCODE_ID, activeItem.id)
                        putExtra(FullscreenScanActivity.EXTRA_FROM_WIDGET, true)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val scanPi = PendingIntent.getActivity(
                        context,
                        appWidgetId * 100 + 99,
                        scanIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.card_barcode, scanPi)
                } else {
                    views.setTextViewText(R.id.tv_barcode_code, "點此新增條碼")
                    views.setViewVisibility(R.id.tv_barcode_code, View.VISIBLE)
                    views.setOnClickPendingIntent(R.id.card_barcode, settingsPendingIntent(context, appWidgetId * 100 + 98))
                }

                // Slots 1-3: pinned barcode buttons
                for (i in 0 until 3) {
                    val item = pageItems.getOrNull(i)
                    if (item != null) {
                        val isActive = activeItem?.id == item.id
                        views.setTextViewText(slotTexts[i], item.label)
                        if (isActive) {
                            val accent = BarcodeBitmapHelper.parseColorSafe(item.colorHex)
                            val activeBmp = BarcodeBitmapHelper.createRoundedRectBitmap(
                                width = 200,
                                height = 88,
                                radiusPx = 24f,
                                fillColor = accent
                            )
                            views.setImageViewBitmap(slotBgs[i], activeBmp)
                            views.setTextColor(slotTexts[i], Color.WHITE)
                        } else {
                            views.setImageViewBitmap(slotBgs[i], inactiveBtnBmp)
                            views.setTextColor(slotTexts[i], idleTextColor)
                        }
                        val selectIntent = Intent(context, BarcodeAppWidgetProvider::class.java).apply {
                            action = ACTION_SELECT_BARCODE
                            putExtra(EXTRA_BARCODE_ID, item.id)
                        }
                        val selectPi = PendingIntent.getBroadcast(
                            context,
                            appWidgetId * 100 + i + 1,
                            selectIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(slotContainers[i], selectPi)
                    } else {
                        views.setTextViewText(slotTexts[i], "未設定")
                        views.setImageViewBitmap(slotBgs[i], inactiveBtnBmp)
                        views.setTextColor(slotTexts[i], emptyTextColor)
                        views.setOnClickPendingIntent(slotContainers[i], settingsPendingIntent(context, appWidgetId * 100 + i + 11))
                    }
                }

                // Slot 4: Flip (Page 1 of PAGE mode) or Settings (Page 2 or SETTINGS mode)
                val isFlip = prefs.fourthBtnMode == FourthBtnMode.PAGE && page == 1
                views.setImageViewBitmap(R.id.img_btn_4_bg, inactiveBtnBmp)
                views.setTextColor(R.id.tv_btn_4, idleTextColor)
                views.setTextViewText(R.id.tv_btn_4, if (isFlip) "翻頁" else "設定")
                views.setImageViewResource(
                    R.id.img_btn_4_icon,
                    if (isFlip) R.drawable.ic_banana_flip else R.drawable.ic_banana_gear
                )
                views.setInt(R.id.img_btn_4_icon, "setColorFilter", idleTextColor)

                val fourthPi = if (isFlip) {
                    val flipIntent = Intent(context, BarcodeAppWidgetProvider::class.java).apply {
                        action = ACTION_FLIP_PAGE
                    }
                    PendingIntent.getBroadcast(
                        context,
                        appWidgetId * 100 + 4,
                        flipIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                } else {
                    settingsPendingIntent(context, appWidgetId * 100 + 44)
                }
                views.setOnClickPendingIntent(R.id.btn_slot_4, fourthPi)

                manager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun settingsPendingIntent(context: Context, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
