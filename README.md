# Trợ lý họp (Android)

App ghi âm, chép lời tiếng Việt và lập biên bản họp theo thể thức NĐ 30/2020, dùng cho mọi cuộc họp: cơ quan nhà nước, đơn vị sự nghiệp, doanh nghiệp, tổ chức.

App ghi âm cuộc họp, chép lời tiếng Việt ngay trên máy (TinyASR), tiến tới soạn biên bản theo NĐ 30/2020/NĐ-CP.

- `app/`: app Kotlin + Jetpack Compose.
- `native/`: cầu nối JNI tới TinyASR (Rust). `native/tinyasr/` là mã nguồn TinyASR (dkaraush/tinyasr, rev 8bdecc4d), giấy phép GPL-3.0-or-later kèm ngoại lệ ở `LICENSE-EXCEPTION.md`.
- Mô hình tiếng Việt `vi.tzf.gz` và `silero_vad.onnx.gz` lấy từ kho TinyASR.
- GitHub Actions dựng APK mỗi lần đẩy mã lên nhánh main.

Giấy phép: GPL-3.0-or-later (theo TinyASR). Phông Be Vietnam Pro: SIL Open Font License.

## Bản web (iPhone, iPad, máy tính bảng, laptop)

Thư mục `web/` là bản web cài được (PWA), đăng tự động lên GitHub Pages. Mở bằng Safari trên iPhone/iPad rồi chọn Thêm vào Màn hình chính; trên laptop mở bằng Chrome hoặc Edge rồi chọn Cài đặt ứng dụng. Dữ liệu lưu ngay trong trình duyệt của máy. Bộ nén MP3 dùng lamejs (LGPL-3.0).
