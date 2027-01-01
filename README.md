# Tools (chưa cập nhật readme do lười)






**Tools** là ứng dụng tiện ích Android đa năng hoạt động hoàn toàn ngoại tuyến, tích hợp **22 công cụ** thuộc 5 nhóm: đo lường, cảm biến, phát tín hiệu, tiện ích hằng ngày và phòng thí nghiệm Vật lý tương tác.

## Điểm nổi bật

- **100% Offline:** Không yêu cầu quyền `INTERNET`, không quảng cáo, không thu thập dữ liệu.
- **Cài đặt tập trung ở Menu chính:** Nút bánh răng góc trên phải gom gọn **Sáng / Tối AMOLED (`#000000`)**, **Ngôn ngữ (`VI / EN`)** và **Thông tin máy**.
- **Giao diện tối giản & nhất quán:** Viền màu mảnh theo từng nhóm (`0.8dp`, dịu mắt trên cả nền Sáng và Tối), kèm **22 icon vector nét mảnh** tự thiết kế.
- **Hỗ trợ xoay ngang tự nhiên cho Vật lý:** Khi xoay điện thoại, cả **Quang học**, **Điện từ học** và **Cơ học** tự động chuyển sang bố cục **2 cột song song** (mô phỏng lớn bên trái, điều khiển cuộn độc lập bên phải).
- **Trải nghiệm mượt mà:** Khóa cuộn trang khi thao tác trên bảng mô phỏng Vật lý, giữ nguyên vị trí cuộn trang chủ khi quay lại từ công cụ.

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
| **Loa** | Thử loa theo tần số và đẩy nước (`165 Hz`) |
| **LED** | Chữ neon cuộn ngang toàn màn hình |

### 4. Tiện ích (4 trên Menu + Thông tin máy trong Cài đặt)
| Công cụ | Mô tả |
| --- | --- |
| **Đồng hồ** | Bấm giờ, kiểm tra phản xạ và đồng hồ cờ vua |
| **Ngẫu nhiên** | Tung đồng xu, gieo xúc xắc, chọn số ngẫu nhiên |
| **Đếm lượt** | Bộ đếm có lưu trạng thái tự động |
| **Đếm nhịp** | Metronome tùy chỉnh `BPM` |
| **Thông tin máy** | Tổng quan phần cứng & cảm biến *(mở từ nút Cài đặt)* |

### 5. Vật lý (3 — hỗ trợ xoay ngang 2 cột)
| Công cụ | Mô tả |
| --- | --- |
| **Quang học** | Bàn trắng vô tận (kéo 1 ngón, chụm 2 ngón thu phóng, kéo vật không giới hạn, nhập `d₁`/`L`, ảnh `A'B'` khớp giao điểm tia); Lưỡng chất phẳng (định luật Snell, bóng, 3 nguồn sáng); Lăng kính (tán sắc ánh sáng trắng, PXTP mặt bên + khúc xạ ra mặt đáy chuẩn SGK với đủ 6 góc `i₁, r₁, r₂, r₂', r₃, i₃`) |
| **Điện từ học** | Bảng lắp mạch điện tương tác; tính nhanh (`R = ρl/S`, định luật Ôm); bàn thí nghiệm từ trường (nam châm, la bàn, ống dây, dòng điện thẳng, **vòng dây gắn điện kế `G`** cảm ứng điện từ) |
| **Cơ học** | 4 chế độ gồm **Ném xiên**, **Con lắc** (đơn & lò xo), **Va chạm 1D** (có đơn vị `kg·m/s`), và **Hấp dẫn** (Hệ Mặt Trời, Trái Đất – Trăng, chụm 2 ngón thu phóng, tốc độ chung `0,5× – 2,0×`) |

## Thông số kỹ thuật

| Thành phần | Phiên bản / Cấu hình |
| --- | --- |
| Ngôn ngữ | Kotlin `1.9.24` (Java `17`) |
| Android Gradle Plugin | `8.5.2` |
| Gradle | `8.7` |
| `minSdk` | `26` (Android 8.0+) |
| `compileSdk` / `targetSdk` | `34` |
| Thư viện chính | `core-ktx:1.13.1`, `appcompat:1.7.0`, `material:1.12.0` |
| Quy mô mã nguồn | **79 file** (19 Kotlin, 54 XML, kèm 22 icon vector & 3 layout ngang) |

## Cấu trúc mã nguồn chính

```text
app/src/main/
├── java/com/example/pocketsensor/
│   ├── MainActivity.kt              # Menu chính, hộp thoại Cài đặt & các công cụ
│   ├── LangManager.kt               # Quản lý song ngữ VI / EN
│   ├── ModernInputDialog.kt         # Hộp thoại nhập số hiện đại
│   ├── RulerView.kt                 # Thước đo cm / inch
│   ├── ProtractorView.kt            # Thước đo độ
│   ├── BubbleLevelView.kt           # Thước thủy cân bằng
│   ├── ScrewGaugeView.kt            # Đo kích thước ốc vít
│   ├── CompassView.kt               # La bàn
│   ├── SpeedTrackingService.kt      # Dịch vụ đo tốc độ GPS
│   ├── VibrationGraphView.kt        # Đồ thị rung chấn
│   ├── LedActivity.kt               # Chữ LED cuộn ngang
│   ├── ChessClockActivity.kt        # Đồng hồ cờ vua
│   ├── PhysicsActivity.kt           # Màn hình Quang học
│   ├── OpticsPlaygroundView.kt      # Bàn trắng Quang học, Lưỡng chất, Lăng kính
│   ├── ElectricityActivity.kt       # Màn hình Điện từ học
│   ├── CircuitBoardView.kt          # Bảng lắp mạch điện
│   ├── MagnetFieldView.kt           # Từ trường & vòng dây gắn G
│   ├── MechanicsActivity.kt         # Màn hình Cơ học
│   └── MechanicsView.kt             # Ném xiên, Con lắc, Va chạm, Hấp dẫn
└── res/
    ├── drawable/                    # Viền thẻ mảnh & 22 icon vector tối giản
    ├── layout/                      # Giao diện dọc
    └── layout-land/                 # Giao diện ngang 2 cột cho 3 mục Vật lý
```

## Cài đặt & Build

1. Tải **APK** mới nhất tại mục **Releases**, hoặc clone repository / giải nén mã nguồn.
2. Mở dự án bằng **Android Studio** (khuyến nghị JDK `17`).
3. Đồng bộ Gradle và build APK debug:
   ```bash
   ./gradlew assembleDebug
   ```
4. Hoặc build tự động bằng **GitHub Actions** có sẵn trong repository.

## Quyền riêng tư

Ứng dụng hoàn toàn không kết nối Internet và không gửi bất kỳ dữ liệu nào ra ngoài thiết bị. Các quyền phần cứng (camera, micro, vị trí, đèn flash) chỉ được dùng cục bộ đúng lúc bạn mở công cụ tương ứng.
