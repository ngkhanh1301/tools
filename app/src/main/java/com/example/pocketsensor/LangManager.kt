package com.example.pocketsensor

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView

object LangManager {
    private const val PREFS_NAME = "galaxy_sensor_prefs"
    private const val KEY_LANG = "app_lang"

    @Volatile
    var isEnglish: Boolean = false
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isEnglish = prefs.getString(KEY_LANG, "vi") == "en"
    }

    fun toggle(context: Context): Boolean {
        isEnglish = !isEnglish
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, if (isEnglish) "en" else "vi")
            .apply()
        return isEnglish
    }

    fun applyToView(view: View) {
        if (!isEnglish) return
        if (view is TextView) {
            val txt = view.text?.toString()
            if (!txt.isNullOrEmpty()) {
                val mapped = tr(txt)
                if (mapped != txt) view.text = mapped
            }
            if (view is EditText) {
                val hint = view.hint?.toString()
                if (!hint.isNullOrEmpty()) {
                    val mappedHint = tr(hint)
                    if (mappedHint != hint) view.hint = mappedHint
                }
            }
        }
        val desc = view.contentDescription?.toString()
        if (!desc.isNullOrEmpty()) {
            val mappedDesc = tr(desc)
            if (mappedDesc != desc) view.contentDescription = mappedDesc
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyToView(view.getChildAt(i))
            }
        }
    }

    fun tr(input: String): String {
        if (!isEnglish || input.isEmpty()) return input
        val normalized = input.replace("\r\n", "\n")
        EXACT_MAP[normalized]?.let { return it }
        EXACT_MAP[normalized.trim()]?.let { return it }

        var s = normalized

        // Dynamic template translations
        if (s.startsWith("Chi tiết: ")) return "Details: " + s.removePrefix("Chi tiết: ")
        if (s.startsWith("Dịch: ")) return "Text: " + s.removePrefix("Dịch: ")
        if (s.startsWith("Tín hiệu: ")) return "Signal: " + s.removePrefix("Tín hiệu: ")
        if (s.startsWith("Nốt: ")) return "Note: " + s.removePrefix("Nốt: ")
        if (s.startsWith("Đỉnh nốt: ")) return "Peak note: " + s.removePrefix("Đỉnh nốt: ")
        if (s.startsWith("Tổng: ")) return "Total: " + s.removePrefix("Tổng: ")
        if (s.startsWith("Lịch sử: ")) return "History: " + s.removePrefix("Lịch sử: ")
        if (s.startsWith("Tọa độ: ")) return "Coords: " + s.removePrefix("Tọa độ: ")
        if (s.startsWith("Sai số GPS: ")) return "GPS accuracy: " + s.removePrefix("Sai số GPS: ")
        if (s.startsWith("Nước: ")) return "Moves: " + s.removePrefix("Nước: ")
        if (s.startsWith("Chéo:   ")) return "Diag:   " + s.removePrefix("Chéo:   ")
        if (s.startsWith("Dọc:    ")) return "Vert:   " + s.removePrefix("Dọc:    ")
        if (s.startsWith("Ngang: ")) return "Horiz: " + s.removePrefix("Ngang: ")
        if (s.startsWith("Đã sao chép ")) return "Copied " + s.removePrefix("Đã sao chép ")
        if (s.startsWith("Đã lưu: ")) return "Saved: " + s.removePrefix("Đã lưu: ")
        if (s.startsWith("Đã chốt mốc 0° (")) {
            return s.replace("Đã chốt mốc 0° (", "0° set (")
                .replace(") • Xoay máy rồi bấm Đo & Giữ", ") • Tilt & tap Hold")
        }
        if (s.startsWith("Đã giữ kết quả: Δα = ")) {
            return s.replace("Đã giữ kết quả: Δα = ", "Held: Δα = ")
                .replace(" • Bấm Đo tiếp để mở khóa", " • Tap Resume to unlock")
        }
        if (s.startsWith("Tốc độ chạy: ")) {
            return "Speed: " + s.removePrefix("Tốc độ chạy: ")
                .replace("Chậm", "Slow")
                .replace("Vừa", "Med")
                .replace("Rất nhanh", "Fast")
                .replace("Nhanh", "Fast")
        }
        if (s.startsWith("Sấp: ")) {
            return s.replace("Sấp: ", "Tails: ").replace("Ngửa: ", "Heads: ")
        }
        if (s.startsWith("Tín hiệu GPS tốt (")) {
            return s.replace("Tín hiệu GPS tốt (", "Good GPS (")
        }
        if (s.startsWith("Tín hiệu yếu (")) {
            return s.replace("Tín hiệu yếu (", "Weak GPS (")
                .replace(" — hãy ra nơi thoáng hơn", " — move outdoors")
        }
        if (s.startsWith("Đã sẵn sàng âm thanh riêng (")) {
            return s.replace("Đã sẵn sàng âm thanh riêng (", "Custom sound ready (")
        }
        if (s.startsWith("Lịch sử gần đây (")) {
            return s.replace("Lịch sử gần đây (", "Recent (")
                .replace(" lần):", " saves):")
        }
        if (s.startsWith("Chưa cân bằng")) {
            return "Not level" + s.removePrefix("Chưa cân bằng")
                .replace(" (đang dùng mốc hiệu chuẩn)", " (calibrated)")
        }
        if (s.startsWith("Tùy chỉnh • Ø ")) {
            return s.replace("Tùy chỉnh • Ø ", "Custom • Ø ")
        }
        if (s.startsWith("Phản xạ cấp tay đua! ")) {
            return "Pro racer reflex! " + tr(s.removePrefix("Phản xạ cấp tay đua! "))
        }
        if (s.startsWith("Rất nhanh! ")) {
            return "Very fast! " + tr(s.removePrefix("Rất nhanh! "))
        }
        if (s.startsWith("Ổn rồi! ")) {
            return "Nice! " + tr(s.removePrefix("Ổn rồi! "))
        }
        if (s.startsWith("Đã tự hiệu chỉnh: ")) {
            return "Calibrated: " + s.removePrefix("Đã tự hiệu chỉnh: ")
        }
        if (s.startsWith("• Hệ điều hành: ")) return s.replace("• Hệ điều hành: ", "• OS: ")
        if (s.startsWith("• Màn hình: ")) return s.replace("• Màn hình: ", "• Display: ")
        if (s.startsWith("• Pin: ")) {
            return s.replace("• Pin: ", "• Battery: ")
                .replace("Đang sạc", "Charging")
                .replace("Dùng pin", "On battery")
                .replace("Nhiệt độ:", "Temp:")
        }
        if (s.startsWith("• Thiết bị: ")) return s.replace("• Thiết bị: ", "• Device: ")
        if (s.startsWith("• Tổng số cảm biến: ")) return s.replace("• Tổng số cảm biến: ", "• Sensors: ")
        if (s.startsWith("• Áp suất kế (Barometer): ")) {
            return s.replace("• Áp suất kế (Barometer): ", "• Barometer: ")
                .replace("Có", "Yes")
                .replace("Không", "No")
        }
        if (s.contains("cảm biến khác")) {
            s = s.replace("... và ", "... and ").replace(" cảm biến khác", " more sensors")
        }
        if (s.contains("Quãng đường:")) {
            s = s.replace("Quãng đường:", "Distance:")
        }
        if (s.contains(" (5 đèn + bíp)")) s = s.replace(" (5 đèn + bíp)", " (5 lights + beep)")
        if (s.contains(" (âm thanh riêng)")) s = s.replace(" (âm thanh riêng)", " (custom sound)")
        if (s.contains("Cờ-lê")) {
            s = s.replace("Thân ", "Ø").replace("Bước ren thô ", "Pitch ").replace("Ren ", "Pitch ").replace("Cờ-lê ", "Wrench ")
        }
        if (s.contains("không trang bị cảm biến áp suất")) {
            return "No barometer sensor on this device.\nActivates automatically on supported phones."
        }
        if (s.contains("1 ô lưới = 5 mm")) {
            s = s.replace("1 ô lưới = 5 mm", "1 grid = 5 mm")
        }

        // Compass cardinal directions
        if (s.contains(" — ")) {
            val parts = s.split(" — ", limit = 2)
            val dirEn = COMPASS_DIRS[parts[1]]
            if (dirEn != null) return "${parts[0]} — $dirEn"
        }

        return s
    }

    private val COMPASS_DIRS = mapOf(
        "Bắc" to "N",
        "Đông Bắc" to "NE",
        "Đông" to "E",
        "Đông Nam" to "SE",
        "Nam" to "S",
        "Tây Nam" to "SW",
        "Tây" to "W",
        "Tây Bắc" to "NW"
    )

    private val EXACT_MAP: Map<String, String> = mapOf(
        // Header & Groups
        "ĐO LƯỜNG" to "MEASURE",
        "CẢM BIẾN" to "SENSORS",
        "PHÁT TÍN HIỆU" to "SIGNAL",
        "TIỆN ÍCH" to "UTILITIES",
        "Quay lại" to "Back",
        "Đổi chế độ sáng tối" to "Toggle theme",
        "Đổi ngôn ngữ" to "Switch language",

        // 19 Card Titles
        "Thước" to "Ruler",
        "Thước đo độ" to "Protractor",
        "Cân bằng" to "Level",
        "Ốc vít" to "Screws",
        "La bàn" to "Compass",
        "Tốc độ" to "Speed",
        "Âm thanh" to "Sound",
        "Ánh sáng" to "Light",
        "Rung chấn" to "Shake",
        "Áp suất" to "Barometer",
        "Màu sắc" to "Colors",
        "Morse" to "Morse",
        "Loa" to "Speaker",
        "LED" to "LED",
        "Đồng hồ" to "Timers",
        "Ngẫu nhiên" to "Random",
        "Đếm lượt" to "Counter",
        "Đếm nhịp" to "Metronome",
        "Thông tin máy" to "Device Info",

        // 19 Card Subtitles
        "cm • inch" to "cm • inch",
        "Góc 0°–360°" to "0°–360° Angle",
        "Góc nghiêng X/Y" to "X/Y Tilt",
        "Size M2–M12" to "M2–M12 Size",
        "Hướng • Từ trường" to "Heading • EMF",
        "GPS offline" to "Offline GPS",
        "Cường độ • Tần số" to "dB • Tuner",
        "Cường độ Lux" to "Lux Level",
        "Đồ thị rung động" to "Live Graph",
        "hPa • Độ cao" to "hPa • Altitude",
        "Đo màu • Phối màu" to "Picker • Palette",
        "Phát & Dịch • Thư viện mã Morse" to "Send & Decode • Library",
        "Thử loa • Đẩy nước" to "Test • Water Eject",
        "Nhập d₁ ✎" to "Set d₁ ✎",
        "Nhập L (O₁O₂) ✎" to "Set L (O₁O₂) ✎",
        "Nhập d₁" to "Set d₁",
        "Nhập L (O₁O₂)" to "Set L (O₁O₂)",
        "Chữ neon cuộn ngang" to "Scrolling Banner",
        "Bấm giờ • Phản xạ • Cờ vua" to "Cube • F1 • Chess",
        "Xu • Xúc xắc • Chọn số" to "Coin • Dice • Pick",
        "Lưu tự động" to "Auto-save",
        "Metronome • BPM" to "BPM • Beat",
        "Phần cứng • Cảm biến" to "Hardware • Sensors",

        // Ruler
        "Đặt sát cạnh • Kéo vạch để đo" to
            "Align to edge • Drag to measure",

        // Protractor
        "Góc hiện tại" to "Current",
        "Mốc 0°" to "Zero 0°",
        "Góc đo (Δα)" to "Measured (Δα)",
        "Góc lệch Δα" to "Delta Δα",
        "Chốt mốc 0°" to "Set 0°",
        "Đo & Giữ" to "Hold",
        "Đo tiếp" to "Resume",
        "Đặt lại" to "Reset",
        "Đặt làm 0°" to "Set 0°",
        "Kéo kim 360° hoặc xoay máy — bấm Chốt mốc 0° để đo góc" to
            "Drag 360° or tilt device — tap Set 0° to measure",
        "Đang tiếp tục đo góc • Bấm Đo & Giữ để khóa kết quả" to
            "Live angle • Tap Hold to lock",
        "Đã giữ kết quả đo • Bấm Đo tiếp để tiếp tục cập nhật" to
            "Held • Tap Resume to unlock",

        // Level
        "Đặt máy lên bề mặt cần đo" to "Place on a flat surface",
        "Cân bằng chuẩn (0°)" to "Level (0°)",

        // Screw
        "Mẹo: Đặt nhẹ ốc/bu-lông lên màn hình (nên có dán cường lực để tránh xước)." to
            "Tip: Rest bolt gently on screen (use a protector).",
        "Tùy chỉnh" to "Custom",
        "M6 • Ø6.0 • Ren 1.0 • Cờ-lê 10 mm" to
            "M6 • Ø6.0 • Pitch 1.0 • Wrench 10 mm",

        // Compass
        "0° — Bắc" to "0° — N",
        "Bắc" to "N",
        "Đông" to "E",
        "Nam" to "S",
        "Tây" to "W",
        "Đông Bắc" to "NE",
        "Đông Nam" to "SE",
        "Tây Nam" to "SW",
        "Tây Bắc" to "NW",
        "Đ" to "E",
        "Từ trường (EMF)" to "EMF Field",
        "Mức nền bình thường (~30–60 µT)" to "Normal (~30–60 µT)",
        "Từ trường hơi cao hơn mức nền" to "Slightly above normal field",
        "Phát hiện từ trường mạnh (nam châm / loa / thiết bị điện)!" to
            "Strong EMF interference!",
        "Độ chính xác: Đang kiểm tra..." to "Accuracy: Checking...",
        "Độ chính xác: Cao" to "Accuracy: High",
        "Độ chính xác: Trung bình" to "Accuracy: Medium",
        "Độ chính xác thấp — xoay máy hình số 8 để hiệu chuẩn" to
            "Low accuracy — figure-8 tilt",
        "Thiết bị không trang bị cảm biến la bàn / từ trường" to
            "No compass sensor found",
        "Tính năng tự động hoạt động trên máy có cảm biến từ trường." to
            "Works automatically on devices with a magnetometer.",

        // Speed GPS
        "Bắt đầu GPS" to "Start GPS",
        "Dừng GPS" to "Stop GPS",
        "Tối đa" to "Max",
        "Trung bình" to "Avg",
        "Quãng đường" to "Distance",
        "Sai số GPS: -- m" to "GPS accuracy: -- m",
        "Tọa độ: --" to "Coords: --",
        "Giữ GPS chạy nền khi tắt màn (hiện thông báo)" to
            "Keep GPS running in background (notification)",
        "Bấm Bắt đầu để dùng GPS offline" to
            "Tap Start for offline GPS",
        "Đang dò tín hiệu vệ tinh GPS..." to "Searching for GPS satellites...",
        "Đang theo dõi..." to "Tracking...",
        "Đang dò vệ tinh GPS... (ra ngoài trời sẽ nhanh hơn)" to
            "Searching for satellites... (faster outdoors)",
        "GPS đang tắt — hãy bật Vị trí trong cài đặt máy" to
            "GPS is off — enable Location in Settings",
        "Hãy bật Vị trí (GPS) trên thanh trạng thái máy" to
            "Enable Location (GPS) in quick settings",
        "Chưa được cấp quyền Vị trí để dùng GPS" to "Location permission required for GPS",
        "Cần quyền Vị trí để đo tốc độ GPS" to "Location permission needed for GPS",
        "Không khởi tạo được GPS" to "Could not start GPS",
        "Đã tạm dừng đo GPS" to "GPS paused",
        "Đang đo tốc độ" to "Tracking speed",
        "Đo tốc độ GPS" to "GPS Speedometer",
        "Thông báo tối giản khi đo tốc độ nền" to "Minimal notification for background GPS",

        // Noise / Audio
        "Bắt đầu đo" to "Start",
        "Dừng đo" to "Stop",
        "Yên tĩnh" to "Quiet",
        "Đỉnh cao" to "Peak",
        "Tần số âm thanh (Tuner)" to "Tuner",
        "Nốt: --" to "Note: --",
        "Đỉnh nốt: --" to "Peak note: --",
        "Hiệu chuẩn micro (bù dB)" to "Mic offset (dB)",
        "Tự hiệu chỉnh dB (theo độ ồn nền)" to "Auto-cal dB (ambient)",
        "Đang lấy mẫu nền (~2s)..." to "Sampling ambient noise (~2s)...",
        "Bắt đầu ghi âm (.WAV)" to "Record WAV",
        "Dừng & Lưu file (.WAV)" to "Stop & Save",
        "Hoạt động độc lập hoặc song song với đo dB • lưu tại Music/Tools/" to
            "Works standalone or with dB meter • saved to Music/Tools/",
        "Bấm Bắt đầu đo để cấp quyền Micro" to "Tap Start to grant Mic permission",
        "Cần quyền Micro để đo độ ồn" to "Mic permission required",
        "Chưa được cấp quyền Micro" to "Mic permission denied",
        "Micro không sẵn sàng" to "Microphone unavailable",
        "Không khởi tạo được Micro" to "Could not start Microphone",
        "Không ghi âm được trên máy này" to "Recording not supported on this device",
        "Không tạo được file ghi âm" to "Could not create audio file",
        "Chưa có dữ liệu ghi âm" to "No recorded audio yet",
        "Lưu file thất bại" to "Failed to save file",
        "Đã lưu file âm thanh!" to "Audio saved!",
        "Đang ghi âm song song cùng đo dB..." to "Recording alongside dB meter...",
        "Đang ghi âm... bấm Dừng ghi khi xong" to "Recording... tap Stop when done",
        "Yên tĩnh (phòng ngủ / thư viện)" to "Quiet (bedroom / library)",
        "Vừa phải (văn phòng / nói chuyện)" to "Moderate (office / speech)",
        "Hơi ồn (quán cà phê / quạt lớn)" to "Loud (cafe / fan)",
        "Ồn lớn (giao thông / loa mạnh)" to "Very loud (traffic / speaker)",

        // Light
        "CƯỜNG ĐỘ ÁNH SÁNG" to "LIGHT INTENSITY",
        "Đang đọc cảm biến..." to "Reading sensor...",
        "Mức tham khảo nhanh" to "Quick reference",
        "• 0 – 50 lux: Tối / phòng ngủ\n• 50 – 100 lux: Hành lang / đèn ngủ\n• 100 – 300 lux: Phòng khách / sinh hoạt\n• 300 – 650 lux: Bàn làm việc, đọc sách chuẩn\n• 1000+ lux: Ngoài trời / rất sáng" to
            "• 0 – 50 lux: Dark / bedroom\n• 50 – 100 lux: Hallway / night light\n• 100 – 300 lux: Living room\n• 300 – 650 lux: Desk & reading\n• 1000+ lux: Outdoors / bright",
        "Rất tối — hợp phòng ngủ" to "Very dark — bedroom",
        "Dịu — sinh hoạt nhẹ" to "Dim — ambient",
        "Đủ sáng — học & làm việc tốt" to "Ideal — study & work",
        "Rất sáng — gần cửa sổ / đèn mạnh" to "Bright — window / strong lamp",
        "Ánh sáng gắt / ngoài trời" to "Direct sunlight / outdoors",

        // Vibration
        "Hiện tại" to "Current",
        "Đỉnh cao nhất" to "Peak",
        "Tạm dừng" to "Pause",
        "Tiếp tục" to "Resume",
        "Xóa đồ thị" to "Clear",
        "Bảng đối chiếu độ rung thực tế" to "Vibration reference",
        "• 0.0 – 0.3 m/s² : Mặt bàn yên tĩnh, gần như không rung\n• 0.3 – 1.5 m/s² : Bước chân gần, điện thoại rung nhẹ\n• 1.5 – 3.0 m/s² : Quạt chạy, xe tải đi ngang, máy giặt vắt\n• 3.0 – 5.0 m/s² : Rung rõ rệt, đặt sát loa bass hoặc động cơ\n• Trên 5.0 m/s² : Rung rất mạnh, va chạm hoặc gõ trực tiếp" to
            "• 0.0 – 0.3 m/s² : Still desk, virtually none\n• 0.3 – 1.5 m/s² : Nearby footsteps, light buzz\n• 1.5 – 3.0 m/s² : Fan, passing truck, washer\n• 3.0 – 5.0 m/s² : Strong, near bass or motor\n• Over 5.0 m/s² : Heavy shock or direct tap",
        "Rung nhẹ" to "Light",
        "Rung rõ rệt" to "Noticeable",
        "Rung rất mạnh" to "Strong",
        "Đã tạm dừng đồ thị" to "Graph paused",
        "Đã đặt lại đồ thị" to "Graph cleared",

        // Barometer
        "ÁP SUẤT KHÍ QUYỂN" to "AIR PRESSURE",
        "Độ cao ước tính" to "Est. Altitude",
        "Chênh lệch từ mốc" to "Relative Height",
        "Đang kiểm tra cảm biến áp suất..." to "Checking barometer sensor...",
        "Đặt mốc 0 m" to "Set 0 m",
        "Xóa mốc" to "Clear 0",
        "Đang đo chênh lệch từ mốc 0 m" to "Measuring relative to 0 m",
        "Đã chốt mốc 0 m • Di chuyển rồi bấm Đo & Giữ" to "0 m set • Move & tap Hold",
        "Sẵn sàng — đi thang máy hoặc lên dốc để xem độ cao đổi" to
            "Ready — move up/down to track",
        "Không có" to "N/A",
        "Thiết bị này không trang bị cảm biến áp suất (Barometer).\nTính năng tự bật trên các dòng máy có phần cứng này." to
            "No barometer sensor on this device.\nActivates automatically on supported phones.",

        // Color Picker
        "Bật Camera" to "Camera On",
        "Tắt Camera" to "Camera Off",
        "Giữ màu" to "Hold",
        "Chép" to "Copy",
        "Nhập HEX (#10B981)" to "HEX (#10B981)",
        "Áp dụng" to "Apply",
        "Gợi ý phối màu chuẩn (chạm để sao chép)" to "HSL palettes (tap to copy)",
        "Bổ túc (tương phản)" to "Complementary",
        "Tương đồng (dịu mắt)" to "Analogous",
        "Tam giác (cân bằng)" to "Triadic",
        "Đơn sắc (tối giản)" to "Monochromatic",
        "Cần quyền Camera để đo màu trực tiếp" to "Camera permission required",
        "Không mở được camera" to "Could not open camera",
        "Máy không có camera khả dụng" to "No camera available",
        "Nhập mã HEX 6 ký tự (VD: #10B981)" to "Enter 6-digit HEX (e.g. #10B981)",

        // Morse
        "Phát & Dịch" to "Send & Decode",
        "Thư viện" to "Library",
        "Bật đèn pin" to "Torch On",
        "BẬT ĐÈN PIN" to "TORCH ON",
        "TẮT ĐÈN PIN" to "TORCH OFF",
        "Chớp SOS" to "SOS",
        "Chớp SOS khẩn cấp" to "SOS Flash",
        "Dừng chớp" to "Stop",
        "Phát mã Morse" to "Send Morse",
        "Dừng phát" to "Stop",
        "Đèn" to "Light",
        "Tiếng" to "Sound",
        "Rung" to "Vibe",
        "Ví dụ: HELLO hoặc SOS" to "e.g. HELLO or SOS",
        "Mã Morse sẽ hiện ở đây" to "Morse code here",
        "Dịch mã Morse từ âm thanh (Mic)" to "Decode Morse from Mic",
        "Bấm Nghe rồi phát tiếng bíp Morse gần micro" to "Tap Listen near Morse beeps",
        "Nghe & Dịch" to "Listen",
        "Dừng nghe" to "Stop",
        "Lắng nghe..." to "Listening...",
        "Đang nghe tiếng bíp Morse..." to "Listening for Morse beeps...",
        "Đã dừng nghe" to "Stopped",
        "Dịch: --" to "Text: --",
        "Tín hiệu: --" to "Signal: --",
        "CHỮ CÁI (A – Z)" to "LETTERS (A – Z)",
        "CHỮ SỐ (0 – 9)" to "DIGITS (0 – 9)",
        "Hãy chọn ít nhất 1 chế độ phát: Đèn, Tiếng hoặc Rung" to
            "Pick 1+ mode: Light, Sound, Vibe",
        "Nhập chữ cần phát mã Morse trước nhé" to "Enter text for Morse first",
        "Không có ký tự hợp lệ (dùng A-Z, 0-9)" to "No valid chars (use A–Z, 0–9)",
        "Máy không có đèn flash sau" to "No rear flash available",

        // Speaker
        "TẦN SỐ PHÁT" to "FREQUENCY",
        "Nhập tần số (100 - 4000 Hz)" to "Frequency (100–4000 Hz)",
        "Mốc tần số phổ biến" to "Quick presets",
        "100 Hz\nTrầm" to "100 Hz\nBass",
        "165 Hz\nĐẩy nước" to "165 Hz\nEject",
        "440 Hz\nNốt La" to "440 Hz\nNote A",
        "1000 Hz\nTest tai" to "1000 Hz\nEar Test",
        "2000 Hz\nGiọng" to "2000 Hz\nVocal",
        "4000 Hz\nCao" to "4000 Hz\nHigh",
        "Trái" to "Left",
        "Cả hai" to "Both",
        "Phải" to "Right",
        "Phát âm thử loa" to "Play Tone",
        "Dừng phát âm" to "Stop Tone",
        "Đẩy nước / bụi (165 Hz)" to "Water Eject (165 Hz)",
        "Mẹo: Tăng âm lượng media lên ~80–100% và hướng loa xuống dưới khi chạy chế độ đẩy nước." to
            "Tip: Set volume ~80–100% and point speaker down for water eject.",
        "Nhập tần số từ 100 đến 4000 Hz" to "Enter frequency from 100 to 4000 Hz",

        // LED
        "Nội dung chữ LED" to "LED Text",
        "Ví dụ: XIN CHÀO GALAXY" to "e.g. HELLO WORLD",
        "Chọn màu neon" to "Neon color",
        "Màu 1" to "Color 1",
        "Màu 2" to "Color 2",
        "Màu 3" to "Color 3",
        "Màu 4" to "Color 4",
        "Màu 5" to "Color 5",
        "Tốc độ chạy: Vừa" to "Speed: Med",
        "Mở toàn màn hình ngang" to "Launch Banner",
        "Chạm màn hình để thoát LED" to "Tap anywhere to exit LED",

        // Timers (Rubik / F1 / Chess)
        "Bấm giờ" to "Cube",
        "Phản xạ" to "F1 Reflex",
        "Cờ vua" to "Chess",
        "Sẵn sàng" to "Ready",
        "Giữ tay ~0.45s đến khi xanh lá → nhả để chạy" to "Hold ~0.45s until green → release",
        "Giữ tay ~0.45s để bắt đầu lượt mới" to "Hold ~0.45s to start next solve",
        "Giữ yên tay..." to "Keep holding...",
        "SẴN SÀNG! Nhả tay để bắt đầu" to "READY! Release to start",
        "Nhả hơi sớm — giữ ~0.45s đến khi xanh lá nhé" to "Too early — hold until green",
        "Chạm bất kỳ đâu trong khung để dừng!" to "Tap anywhere to stop!",
        "Tốt nhất (PB)" to "Best (PB)",
        "Gần đây: Chưa có lượt nào" to "Recent: None yet",
        "Xóa lịch sử bấm giờ" to "Clear history",
        "Chạm vào đây để bắt đầu • Chạm thật nhanh khi 5 đèn tắt!" to
            "Tap to start • Hit fast on go!",
        "Chạm vào đây để bắt đầu • Chạm nhanh khi có tín hiệu!" to
            "Tap to start • Tap fast on signal!",
        "Giữ tay trên ô để bắt đầu • Thả tay khi có tín hiệu!" to
            "Hold to start • Release on signal!",
        "Chờ đèn..." to "Wait...",
        "Đợi 5 đèn tắt + tiếng bíp rồi mới chạm!" to "Wait for lights out!",
        "CHẠM!" to "TAP!",
        "THẢ!" to "GO!",
        "BẤM SỚM!" to "EARLY!",
        "THẢ SỚM!" to "EARLY!",
        "Jump Start! Chạm để thử lại" to "Jump Start! Tap to retry",
        "Jump Start! Giữ tay để thử lại" to "Jump Start! Hold to retry",
        "Chạm để thử lại" to "Tap to retry",
        "Giữ tay để thử lại" to "Hold to retry",
        "Chạm ngay khi nghe âm thanh phát ra!" to "Tap as soon as you hear the sound!",
        "Giữ nguyên tay... thả ngay khi nghe tiếng!" to "Hold... release on the sound!",
        "Giữ nguyên tay... đợi 5 đèn tắt + tiếng bíp!" to "Hold... wait for lights out!",
        "Kỷ lục phản xạ nhanh nhất" to "Best reaction time",
        "Kiểu: Chạm / Ấn" to "Mode: Tap",
        "Kiểu: Giữ rồi thả" to "Mode: Hold",
        "5 đèn + Bíp" to "5 Lights",
        "Âm thanh riêng" to "Custom Sound",
        "Chưa có âm thanh riêng — ghi âm hoặc tải file lên" to
            "No custom sound — record or import a file",
        "Ghi âm" to "Record",
        "Dừng ghi" to "Stop",
        "Tải file" to "Import",
        "Nghe thử" to "Preview",
        "Hãy ghi âm hoặc tải file âm thanh trước nhé" to "Record or import a sound first",
        "Chưa có âm thanh nào được lưu" to "No saved sound yet",
        "File âm thanh trống" to "Audio file is empty",
        "Không phát được file âm thanh" to "Could not play audio file",
        "Không đọc được file âm thanh" to "Could not read audio file",
        "Chọn nhanh chế độ" to "Quick presets",
        "Phút mỗi bên" to "Minutes each",
        "Cộng giây / nước" to "Increment (s)",
        "Màn hình chia đôi, nửa trên tự xoay ngược 180° cho người ngồi đối diện." to
            "Split screen with top half flipped 180° for your opponent.",
        "Bắt đầu đồng hồ 2 người" to "Start Clock",
        "Chạm để bắt đầu" to "Tap to start",
        "Thoát" to "Exit",

        // Random
        "Đồng xu" to "Coin",
        "Xúc xắc" to "Dice",
        "Chọn số" to "Number",
        "Tung đồng xu" to "Flip Coin",
        "Sấp: 0  •  Ngửa: 0" to "Tails: 0 • Heads: 0",
        "SẤP" to "TAILS",
        "NGỬA" to "HEADS",
        "Số lượng xúc xắc" to "Dice",
        "Tung xúc xắc" to "Roll Dice",
        "Tổng: --" to "Total: --",
        "Chi tiết: --" to "Details: --",
        "Từ số" to "Min",
        "Đến số" to "Max",
        "Giới hạn nhỏ nhất (Min)" to "Minimum value",
        "Giới hạn lớn nhất (Max)" to "Maximum value",
        "Không lặp lại số đã ra" to "No repeat",
        "Quay số" to "Pick",
        "Lịch sử: --" to "History: --",
        "Khoảng số chưa hợp lệ" to "Invalid range",
        "Khoảng quá lớn cho chế độ không lặp" to "Range too large for no-repeat mode",
        "Đã quay hết tất cả số trong khoảng!" to "All numbers picked!",

        // Counter
        "Số lượt hiện tại" to "Current count",
        "Bước 1" to "+1",
        "Bước 5" to "+5",
        "Bước 10" to "+10",
        "Đặt lại về 0" to "Reset",
        "Tự động lưu số đếm khi thoát ứng dụng" to "Auto-saved when you exit",

        // Metronome
        "Số phách / ô nhịp" to "Beats",
        "Nhập BPM (40–240)" to "BPM (40–240)",
        "Bắt đầu" to "Start",
        "Dừng" to "Stop",
        "Nhập BPM từ 40 đến 240" to "Enter BPM from 40 to 240",
        "Hãy bật Tiếng hoặc Rung trước khi bắt đầu" to "Enable Sound or Vibrate first",
        "Largo (Rất chậm)" to "Largo (Slowest)",
        "Adagio (Chậm)" to "Adagio (Slow)",
        "Andante (Vừa chậm)" to "Andante (Easy)",
        "Moderato (Vừa)" to "Moderato",
        "Allegro (Nhanh)" to "Allegro (Fast)",
        "Vivace (Rất nhanh)" to "Vivace (Fast)",
        "Presto (Cực nhanh)" to "Presto (Max)",

        // Device info
        "TỔNG QUAN PHẦN CỨNG" to "HARDWARE OVERVIEW",
        "DANH SÁCH CẢM BIẾN PHẦN CỨNG" to "SENSOR LIST",
        "Đang đọc thông số máy..." to "Reading device specs...",
        "Đang quét cảm biến..." to "Scanning sensors...",
        "Dọc (Y)" to "Vert (Y)",
        "Ngang (X)" to "Horiz (X)",
        "Ngang: %.2f cm  •  %.2f in" to "Horiz: %.2f cm  •  %.2f in",
        "TUNG?" to "FLIP?",
        "Xóa" to "Clear",
        "Chậm" to "Slow",
        "Vừa" to "Med",
        "Nhanh" to "Fast",
        "Đang sạc" to "Charging",
        "Dùng pin" to "Battery",
        "Có" to "Yes",
        "Không" to "No",
        " (âm thanh riêng)" to " (custom)",
        " (5 đèn + bíp)" to " (5 lights)",
        " (đang dùng mốc hiệu chuẩn)" to " (calibrated)",
        "• Đang đo" to "• Live",
        // --- PHYSICS & ELECTRICITY (clean unified VI -> EN table) ---
        "VẬT LÝ" to "PHYSICS",
        "Quang học" to "Optics",
        "Phản xạ • Khúc xạ" to "Reflection • Refraction",
        "Quang học Playground" to "Optics Playground",
        "Điện từ học" to "Electromagnetism",
        "Mạch điện • Điện từ" to "Circuits • EM Fields",

        // Common controls
        "Xoay ngang" to "Landscape",
        "Xoay dọc" to "Portrait",
        "Mặc định" to "Reset",
        "Về mặc định" to "Reset",
        "Xóa chọn" to "Delete",
        "Xóa" to "Delete",
        "Xóa hết" to "Clear All",
        "Hủy" to "Cancel",
        "Xoay 90°" to "Rotate 90°",
        "Xoay" to "Rotate",

        // Optics tabs & controls
        "Tự do" to "Free",
        "Lưỡng chất" to "Refraction",
        "Lăng kính" to "Prism",
        "Vật – Ảnh" to "Solver",
        "Kéo để di chuyển" to "Drag to move",
        "THÊM QUANG CỤ" to "ADD ELEMENT",
        "+ Thêm" to "+ Add",
        "+ Thêm quang cụ" to "+ Add Element",
        "Thêm quang cụ" to "Add Element",
        "Trục chính" to "Axis",
        "Mặt đất" to "Ground",
        "Thị trường" to "FOV",
        "Tán sắc" to "Disperse",
        "NGUỒN SÁNG" to "LIGHT SOURCE",
        "Tia đơn" to "Single Ray",
        "Điểm sáng" to "Point",
        "Chùm tia" to "Beam",
        "TK HT" to "Cv. Lens",
        "TK PK" to "Cc. Lens",
        "G. lõm" to "Cc.M",
        "G. lồi" to "Cv.M",
        "Gương lõm" to "Cc. Mirror",
        "Gương lồi" to "Cv. Mirror",
        "Gương phẳng" to "Flat Mirror",
        "Gương cầu lõm" to "Concave Mirror",
        "Gương cầu lồi" to "Convex Mirror",
        "Thấu kính hội tụ" to "Convex Lens",
        "Thấu kính phân kỳ" to "Concave Lens",
        "Vật mũi tên AB" to "Object Arrow AB",
        "Mắt (thị trường)" to "Eye (FOV)",
        "Tính & vẽ" to "Solve & Draw",
        "Tiêu cự / Chiết suất" to "Focal / Index",
        "Chiều cao vật h" to "Object height h",
        "Tiêu cự f" to "Focal f",
        "Chiết suất n" to "Index n",
        "Góc xoay" to "Angle",
        "Kích thước" to "Size",
        "Góc tới i" to "Incidence i",
        "Môi trường 1 (n₁)" to "Medium 1 (n₁)",
        "Môi trường 2 (n₂)" to "Medium 2 (n₂)",
        "Độ sâu đáy (h₂)" to "Depth (h₂)",
        "Góc chiết quang A" to "Apex angle A",
        "Góc tới i₁" to "Incidence i₁",
        "Tán sắc ánh sáng trắng: BẬT" to "White light dispersion: ON",
        "Tán sắc ánh sáng trắng: TẮT" to "White light dispersion: OFF",
        "Chạm vào ô số tím để nhập trực tiếp từ bàn phím" to "Tap any purple value box to type a number",

        // Electricity tabs & controls
        "Mạch điện" to "Circuits",
        "Tính nhanh" to "Calculator",
        "Từ trường" to "Magnetism",
        "+ Linh kiện" to "+ Part",
        "Chưa chọn linh kiện" to "No part selected",
        "Chạm 2 chốt/đầu dụng cụ bất kỳ để tự nối dây • Kéo để di chuyển • Chạm khóa K đóng/mở" to "Tap any 2 nodes/terminals to auto-wire • Drag to move • Tap switch K",
        "Định luật Ohm & Công suất" to "Ohm's Law & Power",
        "Điện trở dây dẫn (R = ρl/S)" to "Wire Resistance (R = ρl/S)",
        "Ghép nối tiếp & song song" to "Series & Parallel",
        "Mạch kín toàn phần (E, r, Rₙ)" to "Closed Circuit (E, r, Rₙ)",
        "Tính kết quả" to "Calculate",
        "Nhập số liệu rồi nhấn Tính kết quả" to "Enter values and tap Calculate",
        "Nguồn E,r" to "Source E,r",
        "NT / SS" to "S / P",
        "Đồng" to "Copper",
        "Nhôm" to "Alum.",
        "Nicrom" to "Nichrome",
        "Sắt" to "Iron",
        "Nam châm" to "Magnet",
        "Ống dây" to "Solenoid",
        "Cảm ứng" to "Induction",
        "Dòng ↓ (xuống)" to "Current ↓ (down)",
        "Dòng ↑ (lên)" to "Current ↑ (up)",
        "Đảo cực nam châm (N ↔ S)" to "Flip Magnet Poles (N ↔ S)",
        "Kéo kim la bàn quanh nam châm" to "Drag the compass around the magnet",

        // Mechanics
        "Cơ học" to "Mechanics",
        "Ném xiên • Con lắc • Hấp dẫn" to "Projectile • Pendulum • Gravity",
        "Ném xiên" to "Projectile",
        "Con lắc" to "Pendulum",
        "Va chạm" to "Collision",
        "Hấp dẫn" to "Gravity",
        "▶ Bắn thử" to "▶ Launch",
        "Nhấn Bắn thử để quan sát quỹ đạo" to "Tap Launch to fire projectile",

        // Battery, Screen Test & Reflex Dots (v26.0)
        "Pin & Sạc" to "Battery",
        "Nhiệt độ • Công suất W" to "Temp • Power (W)",
        "Thử màn hình" to "Screen Test",
        "Điểm chết • Cảm ứng" to "Pixels • Touch",
        "Bắt điểm" to "Dot Tap",
        "5 đèn + Bíp" to "5 Lights",
        "Âm thanh riêng" to "Custom Audio",
        "Màn hình" to "Screen",
        "5 đèn" to "5 Lights",
        "Âm thanh" to "Audio",
        "Thành tích vừa chơi" to "Last Run",
        "Kỷ lục mới!" to "New PB!",
        "Độ khó" to "Difficulty",
        "Dễ" to "Easy",
        "Vừa" to "Med",
        "Khó" to "Hard",
        "Chế độ" to "Mode",
        "20 điểm" to "20 Dots",
        "30 giây" to "30 Secs",
        "Bắt đầu chơi" to "Start",
        "Kỷ lục cá nhân (PB)" to "Personal Bests (PB)",
        "Top 5 gần nhất" to "Top 5 Recent",
        "Chưa có lượt chơi nào" to "No runs yet",
        "Theo dõi pin" to "Battery Monitor",
        "Chữ neon cuộn" to "Neon Scroller",
        "Mặt phẳng" to "Flat",
        "Cạnh ngang" to "Side H",
        "Cạnh dọc" to "Side V",
        "Chạm chấm đầu để bắt đầu" to "Tap first dot to start",
        "Trượt" to "Miss",
        "Tọa độ hiện tại" to "Live Coordinates",
        "Đang chờ tín hiệu GPS..." to "Waiting for GPS signal...",
        "Chạm vào ô để sao chép tọa độ" to "Tap to copy coordinates"
    )
}
