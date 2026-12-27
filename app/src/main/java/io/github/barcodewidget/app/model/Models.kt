package io.github.barcodewidget.app.model

enum class BarcodeType(val displayName: String) {
    CODE39("CODE 39"),
    CODE128("CODE 128"),
    EAN13("EAN-13"),
    QR("QR CODE");

    companion object {
        fun fromName(name: String?): BarcodeType =
            entries.firstOrNull { it.name == name } ?: CODE128
    }
}

enum class FourthBtnMode {
    SETTINGS,
    PAGE;

    companion object {
        fun fromName(name: String?): FourthBtnMode =
            entries.firstOrNull { it.name == name } ?: PAGE
    }
}

enum class LayoutMode {
    BOTTOM,
    SIDE,
    AUTO;

    companion object {
        fun fromName(name: String?): LayoutMode =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

data class BarcodeItem(
    val id: String,
    val label: String,
    val format: BarcodeType,
    val code: String,
    val colorHex: String,
    val pinned: Boolean
)

data class WidgetPrefs(
    val fourthBtnMode: FourthBtnMode = FourthBtnMode.PAGE,
    val currentPage: Int = 1,
    val layoutMode: LayoutMode = LayoutMode.AUTO,
    val bgColorHex: String = "#171717",
    val bgOpacity: Int = 88,
    val showCodeText: Boolean = true,
    val autoReturnPage1: Boolean = true,
    val activeBarcodeId: String? = null,
    val releaseUrl: String = DEFAULT_RELEASE_URL
) {
    companion object {
        const val DEFAULT_RELEASE_URL = "https://github.com/YOUR_ACCOUNT/barcode-widget/releases/latest"
    }
}

object AccentPalette {
    val colors = listOf(
        "#10B981" to "翠綠",
        "#F97316" to "活力橘",
        "#3B82F6" to "海藍",
        "#6366F1" to "靛紫",
        "#14B8A6" to "青綠",
        "#F43F5E" to "莓紅",
        "#F59E0B" to "琥珀"
    )
}
