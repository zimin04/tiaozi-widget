package io.github.barcodewidget.app.data

import android.content.Context
import android.content.SharedPreferences
import io.github.barcodewidget.app.model.BarcodeItem
import io.github.barcodewidget.app.model.BarcodeType
import io.github.barcodewidget.app.model.FourthBtnMode
import io.github.barcodewidget.app.model.LayoutMode
import io.github.barcodewidget.app.model.WidgetPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class BarcodeRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        if (!prefs.getBoolean(KEY_INITIALIZED, false)) {
            saveBarcodes(defaultSeeds())
            savePrefs(WidgetPrefs(activeBarcodeId = "seed_carrier"))
            prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
        }
    }

    fun getBarcodes(): List<BarcodeItem> {
        val raw = prefs.getString(KEY_BARCODES, null) ?: return defaultSeeds()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        BarcodeItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            label = obj.optString("label", "條碼"),
                            format = BarcodeType.fromName(obj.optString("format")),
                            code = obj.optString("code", ""),
                            colorHex = obj.optString("colorHex", "#10B981"),
                            pinned = obj.optBoolean("pinned", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            defaultSeeds()
        }
    }

    fun saveBarcodes(items: List<BarcodeItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("format", item.format.name)
                    put("code", item.code)
                    put("colorHex", item.colorHex)
                    put("pinned", item.pinned)
                }
            )
        }
        prefs.edit().putString(KEY_BARCODES, arr.toString()).apply()
    }

    fun getPrefs(): WidgetPrefs {
        return WidgetPrefs(
            fourthBtnMode = FourthBtnMode.fromName(prefs.getString(KEY_FOURTH_MODE, null)),
            currentPage = prefs.getInt(KEY_CURRENT_PAGE, 1).coerceIn(1, 2),
            layoutMode = LayoutMode.fromName(prefs.getString(KEY_LAYOUT_MODE, null)),
            bgColorHex = prefs.getString(KEY_BG_COLOR, "#171717") ?: "#171717",
            bgOpacity = prefs.getInt(KEY_BG_OPACITY, 88).coerceIn(0, 100),
            showCodeText = prefs.getBoolean(KEY_SHOW_CODE_TEXT, true),
            autoReturnPage1 = prefs.getBoolean(KEY_AUTO_RETURN_P1, true),
            activeBarcodeId = prefs.getString(KEY_ACTIVE_ID, null),
            releaseUrl = prefs.getString(KEY_RELEASE_URL, null)
                ?.takeIf { it.isNotBlank() && !it.contains("YOUR_ACCOUNT/barcode-widget") }
                ?: WidgetPrefs.DEFAULT_RELEASE_URL
        )
    }

    fun savePrefs(widgetPrefs: WidgetPrefs) {
        prefs.edit()
            .putString(KEY_FOURTH_MODE, widgetPrefs.fourthBtnMode.name)
            .putInt(KEY_CURRENT_PAGE, widgetPrefs.currentPage.coerceIn(1, 2))
            .putString(KEY_LAYOUT_MODE, widgetPrefs.layoutMode.name)
            .putString(KEY_BG_COLOR, widgetPrefs.bgColorHex)
            .putInt(KEY_BG_OPACITY, widgetPrefs.bgOpacity.coerceIn(0, 100))
            .putBoolean(KEY_SHOW_CODE_TEXT, widgetPrefs.showCodeText)
            .putBoolean(KEY_AUTO_RETURN_P1, widgetPrefs.autoReturnPage1)
            .putString(KEY_ACTIVE_ID, widgetPrefs.activeBarcodeId)
            .putString(KEY_RELEASE_URL, widgetPrefs.releaseUrl.trim())
            .apply()
    }

    fun maxPinnedSlots(mode: FourthBtnMode): Int =
        if (mode == FourthBtnMode.PAGE) 6 else 3

    fun getPinnedPageItems(page: Int, mode: FourthBtnMode): List<BarcodeItem> {
        val pinned = getBarcodes().filter { it.pinned }
        return if (mode == FourthBtnMode.SETTINGS || page <= 1) {
            pinned.take(3)
        } else {
            pinned.drop(3).take(3)
        }
    }

    fun getActiveBarcode(): BarcodeItem? {
        val all = getBarcodes()
        val activeId = getPrefs().activeBarcodeId
        return all.firstOrNull { it.id == activeId }
            ?: all.firstOrNull { it.pinned }
            ?: all.firstOrNull()
    }

    fun exportBackupJson(): String {
        val p = getPrefs()
        val root = JSONObject().apply {
            put("version", 1)
            put("prefs", JSONObject().apply {
                put("fourthBtnMode", p.fourthBtnMode.name)
                put("layoutMode", p.layoutMode.name)
                put("bgColorHex", p.bgColorHex)
                put("bgOpacity", p.bgOpacity)
                put("showCodeText", p.showCodeText)
                put("autoReturnPage1", p.autoReturnPage1)
                put("releaseUrl", p.releaseUrl)
            })
            val arr = JSONArray()
            getBarcodes().forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("label", item.label)
                        put("format", item.format.name)
                        put("code", item.code)
                        put("colorHex", item.colorHex)
                        put("pinned", item.pinned)
                    }
                )
            }
            put("barcodes", arr)
        }
        return root.toString(2)
    }

    fun importBackupJson(jsonStr: String): Result<Int> {
        return runCatching {
            val root = JSONObject(jsonStr)
            val arr = root.getJSONArray("barcodes")
            val imported = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val code = obj.optString("code", "").trim()
                    val label = obj.optString("label", "").trim()
                    if (code.isNotEmpty() && label.isNotEmpty()) {
                        add(
                            BarcodeItem(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                label = label.take(10),
                                format = BarcodeType.fromName(obj.optString("format")),
                                code = code,
                                colorHex = obj.optString("colorHex", "#10B981"),
                                pinned = obj.optBoolean("pinned", false)
                            )
                        )
                    }
                }
            }
            require(imported.isNotEmpty()) { "備份檔內沒有有效的條碼資料" }
            saveBarcodes(imported)

            val pObj = root.optJSONObject("prefs")
            if (pObj != null) {
                val cur = getPrefs()
                savePrefs(
                    cur.copy(
                        fourthBtnMode = FourthBtnMode.fromName(pObj.optString("fourthBtnMode", cur.fourthBtnMode.name)),
                        layoutMode = LayoutMode.fromName(pObj.optString("layoutMode", cur.layoutMode.name)),
                        bgColorHex = pObj.optString("bgColorHex", cur.bgColorHex),
                        bgOpacity = pObj.optInt("bgOpacity", cur.bgOpacity).coerceIn(0, 100),
                        showCodeText = pObj.optBoolean("showCodeText", cur.showCodeText),
                        autoReturnPage1 = pObj.optBoolean("autoReturnPage1", cur.autoReturnPage1),
                        releaseUrl = pObj.optString("releaseUrl", cur.releaseUrl),
                        currentPage = 1,
                        activeBarcodeId = imported.firstOrNull { it.pinned }?.id ?: imported.first().id
                    )
                )
            }
            imported.size
        }
    }

    private fun defaultSeeds(): List<BarcodeItem> = listOf(
        BarcodeItem("seed_carrier", "發票載具", BarcodeType.CODE39, "/AB123+4", "#10B981", true),
        BarcodeItem("seed_cvs", "超商會員", BarcodeType.CODE128, "219800123456", "#F97316", true),
        BarcodeItem("seed_mart", "超市會員", BarcodeType.EAN13, "4710088412348", "#6366F1", true),
        BarcodeItem("seed_qr", "環保杯QR", BarcodeType.QR, "https://cup.example.tw/u/8821", "#14B8A6", true)
    )

    companion object {
        private const val PREFS_NAME = "barcode_widget_store"
        private const val KEY_INITIALIZED = "initialized_v1"
        private const val KEY_BARCODES = "barcodes_json"
        private const val KEY_FOURTH_MODE = "fourth_btn_mode"
        private const val KEY_CURRENT_PAGE = "current_page"
        private const val KEY_LAYOUT_MODE = "layout_mode"
        private const val KEY_BG_COLOR = "bg_color_hex"
        private const val KEY_BG_OPACITY = "bg_opacity"
        private const val KEY_SHOW_CODE_TEXT = "show_code_text"
        private const val KEY_AUTO_RETURN_P1 = "auto_return_page1"
        private const val KEY_ACTIVE_ID = "active_barcode_id"
        private const val KEY_RELEASE_URL = "release_url"
    }
}
