# Trợ lý họp Ban QLDA (Android)

App ghi âm cuộc họp, chép lời tiếng Việt ngay trên máy (TinyASR), tiến tới soạn biên bản theo NĐ 30/2020/NĐ-CP.

- `app/`: app Kotlin + Jetpack Compose.
- `native/`: cầu nối JNI tới TinyASR (Rust). `native/tinyasr/` là mã nguồn TinyASR (dkaraush/tinyasr, rev 8bdecc4d), giấy phép GPL-3.0-or-later kèm ngoại lệ ở `LICENSE-EXCEPTION.md`.
- Mô hình tiếng Việt `vi.tzf.gz` và `silero_vad.onnx.gz` lấy từ kho TinyASR.
- GitHub Actions dựng APK mỗi lần đẩy mã lên nhánh main.

Giấy phép: GPL-3.0-or-later (theo TinyASR). Phông Be Vietnam Pro: SIL Open Font License.
