# 條子（Android 桌面條碼小工具）

完全離線、零網路權限的 Android 桌面條碼小工具，以麻將「六條」呼應條碼意象設計，支援電子發票手機條碼（Code 39）、超商會員條碼（Code 128）、13 碼會員卡（EAN-13）與 QR Code。

## 核心特色

- 移除頂部標題列，放大純白條碼顯示區（點擊條碼進入全螢幕 100% 高亮度掃碼；關閉後直接返回手機桌面）
- 4 按鍵配置：前 3 顆自訂條碼，第 4 顆可在設定切換「直接進設定」或「翻頁模式（雙頁共 6 條碼，第 2 頁第 4 鍵固定為設定）」
- 雙排佈支援：上碼下鍵、左碼右鍵、QR 自動切換
- 自訂背景色與透明度（支援 `0%` 全透明無外框浮於桌布）
- 內建離線圖片辨識（Android Photo Picker，免相簿權限）與相機掃描辨識（CameraX + ZXing）
- 內建 JSON 匯出與匯入備份，未來轉換至 Google Play 商店版本可快速還原
- 零網路權限（`INTERNET` 已移除），保障條碼隱私與 Play 商店審核速度

## 建置指令

```bash
./gradlew testDebugUnitTest assembleRelease bundleRelease
```

簽章設定請參考本機 `keystore/keystore.properties`（已列入 `.gitignore`，請勿將私鑰上傳至公開儲存庫）。

## 正式發佈與下載連結

- 永久最新 APK 下載連結：`https://github.com/zimin04/tiaozi-widget/releases/latest/download/tiaozi.apk`
- GitHub Releases 頁面：`https://github.com/zimin04/tiaozi-widget/releases/latest`
- 親友下載與安裝教學頁（開啟 GitHub Pages `/docs` 後啟用）：`https://zimin04.github.io/tiaozi-widget/`
- 隱私權政策（Play 商店必填）：`https://zimin04.github.io/tiaozi-widget/privacy-policy.html`
