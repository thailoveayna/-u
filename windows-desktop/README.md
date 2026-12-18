# AuraMusic for Windows (`.exe`)

Phiên bản máy tính Windows độc lập của **AuraMusic** (viết bằng Kotlin + Jetpack Compose for Desktop), tách biệt hoàn toàn với dự án Android.

## Tính năng chính
- **4 ngôn ngữ tích hợp**: Tiếng Việt, English, 中文 (简体), 日本語 (hỏi chọn ở lần mở đầu tiên và đổi tức thì trong Cài đặt).
- **Giao diện kính lỏng (Liquid Glass)**: Thanh lọc khu vực & thể loại dẹt gọn nằm ngay trên mục Quick Picks.
- **Lời bài hát sáng từng chữ**: Tự đồng bộ theo giọng hát từ LRCLIB.
- **Phát nhạc trực tuyến & nhạc cục bộ**: Hỗ trợ tìm kiếm trực tuyến và mở file `.mp3`, `.m4a`, `.wav` trên Windows.
- **Đồng bộ với Android**: Xuất/nhập file sao lưu JSON tương thích với AuraMusic Android.

## Cách lấy file cài đặt `.exe` cho Windows

### Cách 1: Tự động build bằng GitHub Actions (Khuyên dùng)
1. Đẩy dự án này lên kho lưu trữ GitHub của bạn (Settings → Push to GitHub).
2. Mở tab **Actions** trên GitHub → chọn workflow **Build AuraMusic Windows (.exe)** → bấm **Run workflow**.
3. Sau khi chạy xong, tải xuống artifact **`AuraMusic-Windows-EXE`** để nhận file cài đặt `AuraMusic-1.0.0.exe`.
   *(Khi bạn tạo git tag dạng `v1.0.0`, workflow sẽ tự động đính kèm file `.exe` vào GitHub Releases.)*

### Cách 2: Tự build trực tiếp trên máy tính Windows
Yêu cầu: **Windows 10/11 (x64)**, **JDK 21**, **Gradle 8.11+** và **WiX Toolset 3.x** (để `jpackage` đóng gói `.exe`).

```powershell
cd windows-desktop
gradle packageExe
```

File cài đặt `.exe` sẽ nằm tại:
`windows-desktop/build/compose/binaries/main/exe/`
