# Tools v11 (Trang chủ lưới 17 thẻ • 20 Công Cụ Galaxy / One UI)

Bộ công cụ tiện ích & cảm biến tối ưu cho **Samsung Galaxy** chạy **One UI** (nền đen AMOLED `#000000`, tràn viền Edge-to-Edge, tiết kiệm pin theo công cụ, rung Haptic sắc nét, giữ nguyên icon gốc).

## Giao diện Trang chủ lưới 2 cột (4 nhóm)
Chạm trực tiếp vào từng thẻ để mở công cụ, bấm nút **`←`** góc trên (hoặc vuốt cạnh quay lại kiểu Samsung One UI) để về trang chủ:

### 1. Đo & Định vị (6 thẻ)
- **Thước:** chiều dài lớn hơn (`680dp`, gần sát đáy màn hình), hiển thị **`0.00 cm` / inch** theo DPI thật.
- **Thước đo độ (`0°–360°`):** nâng cấp **đo trọn vòng `360°`** có **lọc mượt chống nhảy số giống la bàn** (`low-pass + deadband + shortest-arc`), **Chốt mốc A**, bật/tắt **Cảm biến**, và bảng kết quả ngay bên dưới (**Góc hiện tại**, **Mốc A**, **Góc đo `Δα`**).
- **Cân bằng (Thước thủy):** đo góc nghiêng X/Y, rung khi cân `0°`, nhớ mốc hiệu chuẩn.
- **Ốc vít (`M2–M12`):** vòng tròn tỷ lệ thật `1:1`, thông số bước ren & cờ-lê, tùy chỉnh `1.0–25.0 mm`.
- **La bàn (`Hướng & Từ trường`):** `TYPE_ROTATION_VECTOR` mượt chống rung tay, cảnh báo từ trường mạnh (`>= 80 µT`).
- **Tốc độ (GPS):** `km/h`, `m/s`, `mph`, tối đa, trung bình, quãng đường (`km`), sai số & tọa độ; tùy chọn **Giữ GPS chạy nền khi tắt màn** (thông báo tối giản **`Đang đo tốc độ`**).

### 2. Cảm biến (4 thẻ)
- **Âm thanh (`dB` / `Hz` / `Đỉnh nốt` / `.WAV`):** đổi tên từ "Độ ồn" cho ngắn gọn & đúng công năng; nút **`Bắt đầu đo`**, tách riêng **`Bắt đầu ghi âm (.WAV)`** lưu về `Music/Tools/`, kèm **Tự hiệu chỉnh dB**.
- **Ánh sáng (`Lux`):** cường độ sáng thực tế kèm gợi ý mức dùng.
- **Địa chấn:** đồ thị sóng rung trực tiếp, lưu đỉnh, nút tạm dừng.
- **Áp suất (`hPa` / `m`):** tự nhận diện cảm biến Barometer.

### 3. Âm & Đèn (3 thẻ)
- **Morse & Đèn pin (`Phát & Dịch mã Morse - Thư viện`):** tách thành **2 mục riêng (`Phát & Dịch` | `Thư viện`)**:
  - **Phát & Dịch:** phát mã Morse (**Nhấp nháy đèn** hoặc **Tiếng + Rung**), **Nghe & Dịch** tốc độ nhanh (`~11.6 ms`), và **Đèn pin / Chớp SOS** căn đều 2 cột.
  - **Thư viện:** thiết kế lại **lưới 2 cột** gọn đẹp, tách riêng **Chữ cái (`A–Z`)** và **Chữ số (`0–9`)**.
- **Loa:** sóng sine `100–4000 Hz`, nút **165 Hz**, nhập tần số từ bàn phím số, test riêng **Trái / Cả hai / Phải**.
- **LED:** bảng chữ neon cuộn ngang toàn màn hình (5 ô màu có viền sáng báo màu đang chọn).

### 4. Tiện ích (4 thẻ)
- **Timer:** **Bấm giờ Rubik** (giữ để sẵn sàng, Ao5/Best), **Phản xạ F1** (**5 đèn tròn**, 2 nguồn tín hiệu + 2 kiểu bấm) và **Đồng hồ cờ vua** 2 người đối diện (`1+0`, `3+2`, `5+0`, `10+0`, `15+10` + tùy chỉnh).
- **Random:** **Đồng xu**, **Xúc xắc (`1–6` viên)**, **Chọn số** (ghi chú giới hạn Min/Max, tùy chọn không lặp lại).
- **Đếm lượt:** nút lớn có rung haptic, bước nhảy `1 / 5 / 10`, tự lưu khi thoát app.
- **Thông tin máy:** model, Android API, Hz màn hình, % pin, nhiệt độ pin (°C), danh sách cảm biến.

## Cập nhật lên GitHub
Giải nén `tools-v11.zip`, ghi đè **thư mục `app/`** (`activity_main.xml`, `MainActivity.kt`, `ProtractorView.kt`) và **`README.md`** lên repo GitHub cũ → Commit → vào tab **Actions** tải thẳng **`app-debug.apk`**.
