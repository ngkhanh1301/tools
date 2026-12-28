# Tools






Ứng dụng tiện ích Android đa năng hoạt động hoàn toàn ngoại tuyến, tích hợp **22 công cụ** thuộc 5 nhóm: đo lường, cảm biến, phát tín hiệu, tiện ích hằng ngày và mô phỏng Vật lý tương tác.

## Đặc điểm chính

- **100% Offline:** Không yêu cầu quyền `INTERNET`, không quảng cáo, không thu thập dữ liệu người dùng.
- **Song ngữ VI / EN:** Chuyển đổi ngôn ngữ trực tiếp trong ứng dụng thông qua `LangManager`.
- **Sáng / Tối AMOLED:** Hỗ trợ giao diện Sáng và Tối AMOLED (`#000000`) với nút chuyển nhanh.
- **Trải nghiệm liền mạch:** Giữ nguyên vị trí cuộn trang chủ khi quay lại từ các công cụ hoặc khi đổi ngôn ngữ/giao diện.
- **Tương tác trực quan:** Các bài mô phỏng Vật lý vẽ trực tiếp bằng Android Canvas 2D, hỗ trợ kéo thả, thu phóng và tùy chỉnh tham số bằng thanh trượt hoặc nhập số.

## Danh sách 22 công cụ

### 1. Đo lường (6)
| Công cụ | Mô tả |
| --- | --- |
| **Thước** | Đo chiều dài theo `cm • inch` |
| **Thước đo độ** | Đo góc `0°–360°` |
| **Cân bằng** | Thước thủy cân bằng theo trục `X/Y` |
| **Ốc vít** | So sánh kích thước chuẩn `M2–M12` |
| **La bàn** | Hiển thị phương hướng và cường độ từ trường |
| **Tốc độ** | Đo tốc độ di chuyển bằng GPS offline |

### 2. Cảm biến (5)
| Công cụ | Mô tả |
| --- | --- |
| **Âm thanh** | Đo cường độ và tần số âm thanh |
| **Ánh sáng** | Đo cường độ ánh sáng (`Lux`) |
| **Rung chấn** | Đồ thị rung động theo thời gian thực |
| **Áp suất** | Đo áp suất khí quyển (`hPa`) và ước tính độ cao |
| **Màu sắc** | Lấy mẫu màu và phối màu (`HEX`, `RGB`, `HSL`) |

### 3. Phát tín hiệu (3)
| Công cụ | Mô tả |
| --- | --- |
| **Morse** | Phát & dịch mã Morse kèm thư viện ký tự |
| **Loa** | Thử loa theo tần số và chế độ đẩy nước (`165 Hz`) |
| **LED** | Chữ neon cuộn ngang toàn màn hình |

### 4. Tiện ích (5)
| Công cụ | Mô tả |
| --- | --- |
| **Đồng hồ** | Bấm giờ, kiểm tra phản xạ và đồng hồ cờ vua |
| **Ngẫu nhiên** | Tung đồng xu, gieo xúc xắc, chọn số ngẫu nhiên |
| **Đếm lượt** | Bộ đếm có lưu trạng thái tự động |
| **Đếm nhịp** | Metronome tùy chỉnh `BPM` |
| **Thông tin máy** | Tổng quan phần cứng và danh sách cảm biến |

### 5. Vật lý (3)
| Công cụ | Mô tả |
| --- | --- |
| **Quang học** | Phản xạ, khúc xạ và bàn thí nghiệm tự do (thu phóng, nhập `L`, `d₁`) |
| **Điện từ học** | Mạch điện tương tác và bàn thí nghiệm từ trường (tích hợp vòng dây gắn điện kế `G`) |
| **Cơ học** | Ném xiên, Con lắc (đơn & lò xo), Va chạm 1D và Hấp dẫn (Hệ Mặt Trời, Trái Đất – Trăng, thanh thu phóng dọc, tốc độ `0,5× – 2,0×`) |

## Thông số kỹ thuật

| Thành phần | Phiên bản / Cấu hình |
| --- | --- |
| Ngôn ngữ | Kotlin `1.9.24` (Java `17`) |
| Android Gradle Plugin | `8.5.2` |
| Gradle | `8.7` |
| `minSdk` | `26` (Android 8.0+) |
| `compileSdk` / `targetSdk` | `34` |
| Thư viện chính | `core-ktx:1.13.1`, `appcompat:1.7.0`, `material:1.12.0` |
| Quy mô mã nguồn | 47 file (19 Kotlin, 22 XML) |

## Cấu trúc mã nguồn chính

```text
app/src/main/java/com/example/pocketsensor/
├── MainActivity.kt              # Trang chủ & điều phối các công cụ
├── LangManager.kt               # Quản lý song ngữ VI / EN
├── ModernInputDialog.kt         # Hộp thoại nhập số hiện đại
├── RulerView.kt                 # Thước đo cm / inch
├── ProtractorView.kt            # Thước đo độ
├── BubbleLevelView.kt           # Thước thủy cân bằng
├── ScrewGaugeView.kt            # Đo kích thước ốc vít
├── CompassView.kt               # La bàn
├── SpeedTrackingService.kt      # Dịch vụ đo tốc độ GPS
├── VibrationGraphView.kt        # Đồ thị rung chấn
├── LedActivity.kt               # Chữ LED cuộn ngang
├── ChessClockActivity.kt        # Đồng hồ cờ vua
├── PhysicsActivity.kt           # Màn hình Quang học
├── OpticsPlaygroundView.kt      # Bàn thí nghiệm Quang học
├── ElectricityActivity.kt       # Màn hình Điện từ học
├── CircuitBoardView.kt          # Bảng lắp mạch điện
├── MagnetFieldView.kt           # Bàn thí nghiệm từ trường & vòng dây G
├── MechanicsActivity.kt         # Màn hình Cơ học
└── MechanicsView.kt             # Mô phỏng Ném xiên, Con lắc, Va chạm, Hấp dẫn
```

## Cài đặt & Build

1. Clone repository hoặc giải nén mã nguồn.
2. Mở thư mục dự án bằng **Android Studio** (khuyến nghị cấu hình JDK `17`).
3. Đồng bộ Gradle và build APK debug:
   ```bash
   ./gradlew assembleDebug
   ```
4. Ngoài ra có thể build tự động qua **GitHub Actions** (file workflow APK debug).

## Quyền riêng tư

Ứng dụng không kết nối mạng và không gửi bất kỳ dữ liệu nào ra ngoài thiết bị. Các quyền phần cứng (camera, micro, vị trí, đèn flash) chỉ được dùng cục bộ cho đúng công cụ tương ứng khi bạn mở công cụ đó.
