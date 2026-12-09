# 備料即時掃描（Kotlin 原生 Android）

目前版本：0.2.0（相機與 OCR 強化測試版）

## 技術
- Kotlin + Jetpack Compose
- CameraX 後置相機預覽與單次拍照
- Google ML Kit 中文文字辨識
- GitHub Actions 雲端編譯 APK

## 目前功能
1. 相機權限請求。
2. 非阻塞方式啟動 CameraX，顯示相機啟動錯誤。
3. 後置相機即時預覽。
4. 點擊文件位置觸發自動對焦/測光。
5. 可手動開啟或關閉閃光燈。
6. 單次拍照，採用 CameraX 高畫質拍攝模式及 JPEG 品質 95。
7. 使用 ML Kit 中文文字辨識，保留原始辨識文字與換行供人工校對。
8. 辨識完成後切換至確認畫面。
9. 直接以記憶體中的 ImageProxy 交給 OCR，不建立照片檔、不存入相簿；辨識完成後釋放影像資源。

## 掃描建議
- 將紙本工作單平放，避免反光與陰影。
- 讓工作單文字盡量填滿預覽畫面。
- 拍攝前點擊文字區域對焦。
- 小字或密集表格請保持手機穩定、增加光線。
- 閃光燈僅在光線不足時使用，避免紙面反光。

## 尚未完成
- 依實際工作單版型拆解工作單日期、單號、料號、品名與數量。
- 備料項目選取、人工確認與防重複送出。
- Google Apps Script / Google Sheets 寫入。
- Realme RMX5061 實機測試與相機相容性調整。

## 取得 APK
GitHub Actions 完成後，在 Actions 工作流程執行紀錄的 Artifacts 下載 material-prep-debug-apk。
