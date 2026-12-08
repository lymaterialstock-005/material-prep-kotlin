# 備料即時掃描（Kotlin 原生 Android）

目前版本：0.1.0（OCR 相機測試版）

## 技術
- Kotlin + Jetpack Compose
- CameraX 單次拍照
- Google ML Kit 中文文字辨識
- GitHub Actions 雲端編譯 APK

## 目前功能
1. 請求 Android 相機權限。
2. 開啟後置相機預覽。
3. 按一次「拍照辨識」。
4. 使用中文 OCR 辨識工作單。
5. 辨識完成後離開相機，顯示可編輯文字。
6. 照片只暫存於 app cache，辨識完成立即刪除，不保存到相簿。

## 尚未完成
- 工作單欄位拆解與備料項目選擇。
- Google Apps Script / Google Sheets 送出。
- 實機相機測試與錯誤修正。

## 取得 APK
GitHub Actions 完成後，在 Actions 工作流程執行紀錄的 Artifacts 下載 material-prep-debug-apk。
