package com.example.pocketsensor

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import java.util.Date
import java.text.SimpleDateFormat
import java.io.RandomAccessFile
import java.io.FileOutputStream
import android.provider.MediaStore
import android.os.Environment
import android.content.ContentValues
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CaptureRequest
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.graphics.Typeface
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.math.sin
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var cameraManager: CameraManager
    private var torchCameraId: String? = null

    private var accelSensor: Sensor? = null
    private var magSensor: Sensor? = null
    private var rotationVectorSensor: Sensor? = null
    private var lightSensor: Sensor? = null
    private var linearAccelSensor: Sensor? = null
    private var pressureSensor: Sensor? = null

    private var vibrator: Vibrator? = null
    private val prefs by lazy { getSharedPreferences("galaxy_sensor_prefs", Context.MODE_PRIVATE) }

    // UI Header & Tabs
    private lateinit var tvHeaderTitle: TextView
    private lateinit var tvPremiumBadge: TextView
    private var titleTapCount = 0
    private var lastTitleTapMs = 0L
    private lateinit var mainScrollView: ScrollView
    private lateinit var btnThemeToggle: MaterialButton
    private lateinit var btnLangToggle: MaterialButton
    private lateinit var panels: List<LinearLayout>
    private lateinit var panelHome: LinearLayout
    private lateinit var btnHomeBack: MaterialButton
    private lateinit var tvHeaderSubtitle: TextView
    private lateinit var protractorView: ProtractorView
    private lateinit var tvProtHint: TextView
    private lateinit var btnProtBase: MaterialButton
    private lateinit var btnProtReset: MaterialButton
    private lateinit var tvProtCur: TextView
    private lateinit var tvProtBaseVal: TextView
    private lateinit var tvProtDelta: TextView
    private var protSensorEnabled = true
    private var protLocked = false
    private var baroLocked = false
    private var protBaseAngle: Float? = null
    private lateinit var etToneFreq: EditText
    private lateinit var btnApplyFreq: MaterialButton
    private lateinit var ledColorBtns: List<Pair<MaterialButton, Int>>

    // Level
    private lateinit var bubbleLevelView: BubbleLevelView
    private lateinit var tvAngleX: TextView
    private lateinit var tvAngleY: TextView
    private lateinit var tvLevelStatus: TextView
    private lateinit var btnLevelFlat: MaterialButton
    private lateinit var btnLevelSideH: MaterialButton
    private lateinit var btnLevelSideV: MaterialButton
    private var levelMode = 0
    private var smoothEdgeDeg = 0f

    // Compass & EMF
    private lateinit var compassView: CompassView
    private lateinit var tvCompassHeading: TextView
    private lateinit var tvCompassAccuracy: TextView
    private lateinit var tvMagneticValue: TextView
    private lateinit var cardCompassCoords: LinearLayout
    private lateinit var tvCompassCoords: TextView
    private lateinit var tvCompassGpsAcc: TextView
    private lateinit var tvCompassCoordsHint: TextView
    private var lastCompassLocation: Location? = null
    private var compassGpsActive = false
    private val compassLocationListener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            updateCompassCoordsUi(loc)
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }
    private lateinit var progressMagnetic: ProgressBar
    private lateinit var tvMagneticHint: TextView

    // Light
    private lateinit var tvLuxValue: TextView
    private lateinit var progressLux: ProgressBar
    private lateinit var tvLuxLabel: TextView

    // Vibration
    private lateinit var vibrationGraphView: VibrationGraphView
    private lateinit var tvVibCurrent: TextView
    private lateinit var tvVibPeak: TextView
    private lateinit var tvVibStatus: TextView
    private lateinit var btnPauseVib: MaterialButton

    // Barometer
    private lateinit var tvPressureValue: TextView
    private lateinit var tvBaroStatus: TextView
    private lateinit var tvAltitudeAbs: TextView
    private lateinit var tvAltitudeRel: TextView
    private lateinit var btnZeroAltitude: MaterialButton
    private lateinit var btnResetAltitude: MaterialButton

    // Noise (dB)
    private lateinit var tvDbValue: TextView
    private lateinit var noiseGraphView: VibrationGraphView
    private lateinit var progressDb: ProgressBar
    private lateinit var tvDbLabel: TextView
    private lateinit var tvDbAvg: TextView
    private lateinit var tvDbPeak: TextView
    private lateinit var tvDbCalOffset: TextView
    private lateinit var seekDbCalibration: SeekBar
    private lateinit var btnToggleMic: MaterialButton

    // Torch / Morse
    private lateinit var btnTorchToggle: MaterialButton
    private lateinit var btnSosToggle: MaterialButton
    private lateinit var etMorseInput: EditText
    private lateinit var tvMorsePreview: TextView
    private lateinit var btnSendMorse: MaterialButton

    // Screw Gauge
    private lateinit var screwGaugeView: ScrewGaugeView
    private lateinit var tvScrewSpec: TextView
    private lateinit var seekScrewMm: SeekBar

    // Speaker / Tone Generator
    private lateinit var tvToneFreq: TextView
    private lateinit var seekToneFreq: SeekBar
    private lateinit var btnSpeakerLeft: MaterialButton
    private lateinit var btnSpeakerBoth: MaterialButton
    private lateinit var btnSpeakerRight: MaterialButton
    private lateinit var btnToggleTone: MaterialButton
    private lateinit var btnWaterEject: MaterialButton

    // LED Scroller
    private lateinit var etLedText: EditText
    private lateinit var tvLedSpeedLabel: TextView
    private lateinit var seekLedSpeed: SeekBar

    // Timer (Cube / F1 / Chess)
    private lateinit var btnSubCube: MaterialButton
    private lateinit var btnSubF1: MaterialButton
    private lateinit var btnSubChess: MaterialButton
    private lateinit var subPanelCube: LinearLayout
    private lateinit var subPanelF1: LinearLayout
    private lateinit var subPanelChess: LinearLayout
    private lateinit var cubeTouchPad: LinearLayout
    private lateinit var tvCubeTime: TextView
    private lateinit var tvCubeHint: TextView
    private lateinit var tvCubeBest: TextView
    private lateinit var tvCubeAo5: TextView
    private lateinit var tvCubeRecent: TextView

    private lateinit var f1TouchPad: LinearLayout
    private lateinit var f1Lights: List<View>
    private lateinit var tvF1Result: TextView
    private lateinit var tvF1Hint: TextView
    private lateinit var tvF1Best: TextView

    private lateinit var etChessMinutes: EditText
    private lateinit var etChessInc: EditText

    private val timerHandler = Handler(Looper.getMainLooper())
    // Cube states: 0=idle, 1=holding, 2=ready, 3=running
    private var cubeState = 0
    private var cubeStartNs = 0L
    private val cubeSolvesMs = mutableListOf<Long>()
    private val cubeReadyRunnable = Runnable {
        if (cubeState == 1) {
            cubeState = 2
            tvCubeTime.setTextColor(ContextCompat.getColor(this, R.color.accent))
            tvCubeHint.text = LangManager.tr("SẴN SÀNG! Nhả tay để bắt đầu")
            buzzClick(light = false)
        }
    }
    private val cubeTickRunnable = object : Runnable {
        override fun run() {
            if (cubeState == 3) {
                val elapsedMs = (SystemClock.elapsedRealtimeNanos() - cubeStartNs) / 1_000_000L
                tvCubeTime.text = String.format(Locale.getDefault(), "%.3f", elapsedMs / 1000.0)
                timerHandler.postDelayed(this, 16L)
            }
        }
    }

    // F1 states: 0=idle, 1=sequence, 2=go (lights out), 3=result
    // Morse output mode: 0=flash, 1=beep+vibrate
    private lateinit var btnMorseModeFlash: MaterialButton
    private lateinit var btnMorseModeBeep: MaterialButton
    private lateinit var btnMorseModeVibrate: MaterialButton

    // Tab 17: Metronome (BPM)
    private lateinit var tvMetroTempoName: TextView
    private lateinit var tvMetroBpm: TextView
    private lateinit var layoutMetroBeats: LinearLayout
    private lateinit var seekMetroBpm: SeekBar
    private lateinit var etMetroBpm: EditText
    private lateinit var btnMetroToggle: MaterialButton
    private lateinit var btnMetroSound: MaterialButton
    private lateinit var btnMetroVibrate: MaterialButton
    private var metroBpm = 120
    private var metroBeatsPerBar = 4
    private var metroUseSound = true
    private var metroUseVibrate = false
    @Volatile private var isMetroRunning = false
    private var metroThread: Thread? = null
    private val metroTapTimes = ArrayDeque<Long>()

    // Tab 18: Color Picker & Harmony (Camera2 + HSL)
    private lateinit var colorCameraTexture: TextureView
    private lateinit var btnColorCameraToggle: MaterialButton
    private lateinit var btnColorHold: MaterialButton
    private lateinit var viewColorSwatchMain: View
    private lateinit var tvColorHex: TextView
    private lateinit var tvColorRgbHsl: TextView
    private lateinit var etColorHexInput: EditText
    private lateinit var layoutColorHarmonies: LinearLayout
    private var colorCameraDevice: CameraDevice? = null
    private var colorCaptureSession: CameraCaptureSession? = null
    private var isColorCameraOpen = false
    private var isColorHeld = false
    private var currentPickedColor = Color.parseColor("#10B981")
    private val colorSampleRunnable = object : Runnable {
        override fun run() {
            if (isColorCameraOpen && !isColorHeld && currentTab == 18 && colorCameraTexture.isAvailable) {
                sampleCenterColorFromTexture()
            }
            if (isColorCameraOpen && currentTab == 18) {
                timerHandler.postDelayed(this, 130L)
            }
        }
    }
    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) openColorCamera()
        else Toast.makeText(this, LangManager.tr("Cần quyền Camera để đo màu trực tiếp"), Toast.LENGTH_SHORT).show()
    }
    private lateinit var btnMorseTabMain: MaterialButton
    private lateinit var btnMorseTabLib: MaterialButton
    private lateinit var morseSubMain: LinearLayout
    private lateinit var morseSubLib: LinearLayout
    private var morseUseFlash = true
    private var morseUseBeep = false
    private var morseUseVibrate = false
    // Morse audio decoder (Mic)
    private lateinit var btnMorseListen: MaterialButton
    private lateinit var btnMorseDecodeClear: MaterialButton
    private lateinit var tvMorseListenStatus: TextView
    private lateinit var tvMorseDecodedRaw: TextView
    private lateinit var tvMorseDecodedText: TextView
    @Volatile private var isMorseListening = false
    private var pendingMorseListen = false
    private var morseListenThread: Thread? = null
    private val morseCurrentLetter = StringBuilder()
    private val morseDecodedRaw = StringBuilder()
    private val morseDecodedText = StringBuilder()

    // F1 mode & custom audio controls
    private lateinit var btnF1SrcLights: MaterialButton
    private lateinit var btnF1SrcAudio: MaterialButton
    private lateinit var btnF1SrcDots: MaterialButton
    private lateinit var layoutF1Classic: LinearLayout
    private lateinit var cardF1DotsMenu: LinearLayout
    private lateinit var cardF1DotsLast: LinearLayout
    private lateinit var tvDotsLastBadge: TextView
    private lateinit var tvDotsLastMain: TextView
    private lateinit var tvDotsLastMeta: TextView
    private lateinit var btnDotsDiffEasy: MaterialButton
    private lateinit var btnDotsDiffMed: MaterialButton
    private lateinit var btnDotsDiffHard: MaterialButton
    private lateinit var tvDotsDiffDesc: TextView
    private lateinit var btnDotsMode20: MaterialButton
    private lateinit var btnDotsMode30: MaterialButton
    private lateinit var btnDotsStart: MaterialButton
    private lateinit var tvDotsPb20Easy: TextView
    private lateinit var tvDotsPb20Med: TextView
    private lateinit var tvDotsPb20Hard: TextView
    private lateinit var tvDotsPb30Easy: TextView
    private lateinit var tvDotsPb30Med: TextView
    private lateinit var tvDotsPb30Hard: TextView
    private lateinit var tvDotsRecentList: TextView
    private var dotsDiff = 1
    private var dotsTimed = false
    private lateinit var btnF1TrigTap: MaterialButton
    private lateinit var btnF1TrigHold: MaterialButton
    private lateinit var cardF1CustomAudio: LinearLayout
    private lateinit var tvF1AudioStatus: TextView
    private lateinit var btnF1Record: MaterialButton
    private lateinit var btnF1PickAudio: MaterialButton
    private lateinit var btnF1PreviewAudio: MaterialButton

    private var f1SourceMode = 0 // 0=5 lights + beep, 1=custom audio
    private var f1TriggerMode = 0 // 0=tap, 1=hold & release
    private var f1MediaRecorder: MediaRecorder? = null
    private var f1MediaPlayer: MediaPlayer? = null
    private var isF1Recording = false
    private var pendingF1MicRecord = false
    private var f1CustomAudioFile: File? = null

    private var f1State = 0
    private var f1GoNs = 0L
    private var f1BestMs = Long.MAX_VALUE
    private val f1SeqRunnables = mutableListOf<Runnable>()

    // Noise pitch (Hz / Tuner)
    private lateinit var tvPitchHz: TextView
    private lateinit var tvPitchNote: TextView
    private lateinit var tvPitchNotePeak: TextView
    private var peakPitchHz = 0.0
    private var peakPitchNote = "--"
    private lateinit var btnNoiseRecordWav: MaterialButton
    private lateinit var tvNoiseRecStatus: TextView
    @Volatile private var isRecordingNoiseWav = false
    private var wavOutStream: FileOutputStream? = null
    private var wavTempFile: File? = null
    private var wavBytesWritten = 0L
    private lateinit var btnDbAutoCal: MaterialButton
    private var pendingStartNoiseWav = false
    private var pendingDbAutoCal = false
    @Volatile private var isMeasuringDb = false
    @Volatile private var isAutoCalibratingDb = false
    private val autoCalSamples = mutableListOf<Double>()

    // Speedometer (GPS)
    private lateinit var tvSpeedValue: TextView
    private lateinit var tvSpeedUnit: TextView
    private lateinit var btnSpeedKmh: MaterialButton
    private lateinit var btnSpeedMs: MaterialButton
    private lateinit var btnSpeedMph: MaterialButton
    private lateinit var tvSpeedMax: TextView
    private lateinit var tvSpeedAvg: TextView
    private lateinit var tvSpeedDist: TextView
    private lateinit var tvSpeedAcc: TextView
    private lateinit var tvSpeedCoords: TextView
    private lateinit var tvSpeedStatus: TextView
    private lateinit var btnSpeedToggle: MaterialButton
    private lateinit var btnSpeedReset: MaterialButton
    private lateinit var cbSpeedBackground: CheckBox
    private var speedBackgroundEnabled = false
    private var lastNotifUpdateMs = 0L
    private val speedStopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            stopSpeedTracking()
        }
    }

    private lateinit var locationManager: LocationManager
    private var isTrackingSpeed = false
    private var speedUnit = 0 // 0=km/h, 1=m/s, 2=mph
    private var lastSpeedMs = 0.0
    private var maxSpeedMs = 0.0
    private var speedSumMs = 0.0
    private var speedSamples = 0
    private var totalDistM = 0.0
    private var lastGpsLocation: Location? = null

    private val gpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleGpsUpdate(location)
        }
        override fun onProviderDisabled(provider: String) {
            tvSpeedStatus.text = LangManager.tr("GPS đang tắt — hãy bật Vị trí trong cài đặt máy")
        }
        override fun onProviderEnabled(provider: String) {
            if (isTrackingSpeed) tvSpeedStatus.text = LangManager.tr("Đang dò tín hiệu vệ tinh GPS...")
        }
    }

    // Counter
    private lateinit var tvCounterValue: TextView
    private lateinit var btnStep1: MaterialButton
    private lateinit var btnStep5: MaterialButton
    private lateinit var btnStep10: MaterialButton
    private lateinit var btnCounterPlus: MaterialButton
    private lateinit var btnCounterMinus: MaterialButton
    private lateinit var btnCounterReset: MaterialButton
    private var counterValue = 0
    private var counterStep = 1

    // Random
    private lateinit var btnSubCoin: MaterialButton
    private lateinit var btnSubDice: MaterialButton
    private lateinit var btnSubNumber: MaterialButton
    private lateinit var subPanelCoin: LinearLayout
    private lateinit var subPanelDice: LinearLayout
    private lateinit var subPanelNumber: LinearLayout

    private lateinit var tvCoinResult: TextView
    private lateinit var tvCoinStats: TextView
    private lateinit var btnFlipCoin: MaterialButton
    private lateinit var btnResetCoin: MaterialButton
    private var coinHeads = 0
    private var coinTails = 0

    private lateinit var diceCountBtns: List<MaterialButton>
    private lateinit var tvDiceFaces: TextView
    private lateinit var tvDiceDetail: TextView
    private lateinit var tvDiceTotal: TextView
    private lateinit var btnRollDice: MaterialButton
    private var diceCount = 1

    private lateinit var etRandMin: EditText
    private lateinit var etRandMax: EditText
    private lateinit var cbNoRepeat: CheckBox
    private lateinit var tvRandNumber: TextView
    private lateinit var tvRandHistory: TextView
    private lateinit var btnPickNumber: MaterialButton
    private lateinit var btnResetNumber: MaterialButton
    private val usedRandNumbers = mutableSetOf<Int>()
    private val randHistory = mutableListOf<Int>()

    // Device Info
    private lateinit var tvDeviceSpecs: TextView
    private lateinit var tvSensorList: TextView

    // Sensor state
    private val accelValues = FloatArray(3)
    private val magValues = FloatArray(3)
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var hasAccel = false
    private var hasMag = false

    private var smoothXDeg = 0f
    private var smoothYDeg = 0f
    private var rawXDeg = 0f
    private var rawYDeg = 0f
    private var offsetXDeg = 0f
    private var offsetYDeg = 0f
    private var wasBalanced = false

    private var smoothAzimuth = 0f
    private var isCompassInitialized = false
    private var lastShownCompassDeg = -1
    private var lastEmfBuzzTime = 0L

    private var gravityMag = SensorManager.GRAVITY_EARTH
    private var peakVibration = 0f
    private var isVibPaused = false

    private var lastAltitudeAbs = 0f
    private var baseAltitude: Float? = null
    private var hasPressureReading = false
    private var smoothedPressureHpa = 0f
    private var lastDisplayedHpa = -1f

    // Noise meter state
    @Volatile private var isRecordingNoise = false
    private var noiseThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var dbSum = 0.0
    private var dbCount = 0
    private var dbPeak = 0.0
    private var smoothDb = 0.0
    private var dbCalOffset = 0 // -15 .. +15

    // Torch / Morse state
    private var isTorchOn = false
    @Volatile private var isBlinking = false
    private var blinkThread: Thread? = null

    // Tone generator state
    @Volatile private var isTonePlaying = false
    @Volatile private var currentToneFreq = 440.0
    @Volatile private var stereoChannel = 0 // -1 left, 0 both, 1 right
    private var toneThread: Thread? = null
    private var audioTrack: AudioTrack? = null

    // LED state
    private var selectedLedColor = Color.parseColor("#10B981")

    private var isDarkMode = true
    private var savedHomeScrollY = 0
    private var currentTab = -1

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                if (pendingF1MicRecord) {
                    pendingF1MicRecord = false
                    startF1Recording()
                } else if (pendingStartNoiseWav) {
                    pendingStartNoiseWav = false
                    startNoiseWavRecording()
                    startNoiseMeter()
                } else if (pendingMorseListen) {
                    pendingMorseListen = false
                    startMorseListener()
                } else if (pendingDbAutoCal) {
                    pendingDbAutoCal = false
                    startDbAutoCalibration()
                } else {
                    isMeasuringDb = true
                    updateDbMeasureButtonUi()
                    startNoiseMeter()
                }
            } else {
                pendingF1MicRecord = false
                tvDbLabel.text = LangManager.tr("Chưa được cấp quyền Micro")
                Toast.makeText(this, LangManager.tr("Cần quyền Micro để đo độ ồn"), Toast.LENGTH_SHORT).show()
            }
        }

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                startSpeedTracking()
            } else {
                tvSpeedStatus.text = LangManager.tr("Chưa được cấp quyền Vị trí để dùng GPS")
                Toast.makeText(this, LangManager.tr("Cần quyền Vị trí để đo tốc độ GPS"), Toast.LENGTH_SHORT).show()
            }
        }

    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Dù người dùng cho phép hay không, vẫn chạy Foreground Service đo GPS bình thường
        }

    private val f1AudioPickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                copyPickedF1Audio(uri)
            }
        }

    private val morseMap = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
        'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
        'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
        'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
        'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
        'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--",
        '4' to "....-", '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..",
        '9' to "----.", ' ' to "/"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        isDarkMode = prefs.getBoolean("is_dark_mode", true)
        AppCompatDelegate.setDefaultNightMode(
            if (isDarkMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        savedHomeScrollY = savedInstanceState?.getInt("saved_home_scroll_y", 0) ?: 0
        val restoredTab = savedInstanceState?.getInt("saved_current_tab", -1) ?: -1
        WindowCompat.setDecorFitsSystemWindows(window, false)
        LangManager.init(this)
        setContentView(R.layout.activity_main)

        applyOneUiEdgeToEdgeInsets()

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        torchCameraId = findFlashCameraId()

        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
        linearAccelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        offsetXDeg = prefs.getFloat("offset_x", 0f)
        offsetYDeg = prefs.getFloat("offset_y", 0f)
        dbCalOffset = prefs.getInt("db_cal_offset", 0).coerceIn(-15, 15)
        f1BestMs = prefs.getLong("f1_best_ms", Long.MAX_VALUE)
        val savedAudioPath = prefs.getString("f1_custom_audio_path", null)
        if (savedAudioPath != null) {
            val f = File(savedAudioPath)
            if (f.exists() && f.length() > 0L) f1CustomAudioFile = f
        }
        counterValue = prefs.getInt("counter_val", 0)
        counterStep = prefs.getInt("counter_step", 1).coerceIn(1, 10)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        bindViews()
        setupTabsAndButtons()
        setupBarometerAvailability()
        setupCompassAvailability()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (currentTab != -1) {
                    showHome()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
        if (restoredTab >= 0) selectTab(restoredTab) else showHome()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(speedStopReceiver, IntentFilter(SpeedTrackingService.ACTION_BROADCAST_STOP), Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(speedStopReceiver, IntentFilter(SpeedTrackingService.ACTION_BROADCAST_STOP))
        }
    }

    private fun findFlashCameraId(): String? = try {
        cameraManager.cameraIdList.firstOrNull { id ->
            val chars = cameraManager.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (_: Exception) {
        null
    }

    private fun applyOneUiEdgeToEdgeInsets() {
        val header = findViewById<View>(R.id.headerContainer)
        val bottomBar = findViewById<View>(R.id.rootContainer)
        val density = resources.displayMetrics.density
        val baseTop = (14 * density).toInt()
        val baseBottom = (6 * density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootContainer)) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            header.setPadding(header.paddingLeft, sysBars.top + baseTop, header.paddingRight, header.paddingBottom)
            bottomBar.setPadding(bottomBar.paddingLeft, bottomBar.paddingTop, bottomBar.paddingRight, sysBars.bottom + baseBottom)
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        registerSensorsForActiveTab()
        if (currentTab == 15) updateDeviceInfoPanel()
        if (f1SourceMode == 2) refreshReflexDotsMenu()
    }

    override fun onDestroy() {
        try { unregisterReceiver(speedStopReceiver) } catch (_: Exception) {}
        SpeedTrackingService.stop(this)
        super.onDestroy()
    }

    override fun onPause() {
        stopMetronome()
        closeColorCamera()
        super.onPause()
        sensorManager.unregisterListener(this)
        stopCompassGps()
        stopNoiseMeter()
        if (!speedBackgroundEnabled) stopSpeedTracking()
        stopBlinkLoop()
        stopMorseListener()
        setTorch(false)
        stopTone()
        cancelF1Sequence()
        stopF1Recording()
        stopF1MediaPlayer()
        timerHandler.removeCallbacks(cubeReadyRunnable)
        timerHandler.removeCallbacks(cubeTickRunnable)
    }

    private fun registerSensorsForActiveTab() {
        sensorManager.unregisterListener(this)
        if (currentTab != 1) stopCompassGps()
        when (currentTab) {
            0 -> accelSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            16 -> if (protSensorEnabled) accelSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
            1 -> {
                isCompassInitialized = false
                lastShownCompassDeg = -1
                if (rotationVectorSensor != null) {
                    sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
                } else {
                    accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
                }
                magSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
                startCompassGps()
            }
            2 -> lightSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            3 -> {
                if (linearAccelSensor != null) {
                    sensorManager.registerListener(this, linearAccelSensor, SensorManager.SENSOR_DELAY_GAME)
                } else {
                    accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
                }
            }
            4 -> pressureSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    private fun bindViews() {
        panelHome = findViewById(R.id.panelHome)
        btnHomeBack = findViewById(R.id.btnHomeBack)
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle)
        tvPremiumBadge = findViewById(R.id.tvPremiumBadge)
        updatePremiumBadge(isHome = true)
        tvHeaderTitle.setOnClickListener {
            if (currentTab != -1) return@setOnClickListener
            val now = System.currentTimeMillis()
            titleTapCount = if (now - lastTitleTapMs <= 1500L) titleTapCount + 1 else 1
            lastTitleTapMs = now
            if (titleTapCount >= 5) {
                titleTapCount = 0
                buzzClick(light = false)
                showSecretQuestionDialog()
            }
        }
        tvHeaderSubtitle = findViewById(R.id.tvHeaderSubtitle)
        protractorView = findViewById(R.id.protractorView)
        tvProtHint = findViewById(R.id.tvProtHint)
        btnProtBase = findViewById(R.id.btnProtBase)
        btnProtReset = findViewById(R.id.btnProtReset)
        tvProtCur = findViewById(R.id.tvProtCur)
        tvProtBaseVal = findViewById(R.id.tvProtBaseVal)
        tvProtDelta = findViewById(R.id.tvProtDelta)
        etToneFreq = findViewById(R.id.etToneFreq)
        btnApplyFreq = findViewById(R.id.btnApplyFreq)
        mainScrollView = findViewById(R.id.mainScrollView)
        btnThemeToggle = findViewById(R.id.btnThemeToggle)
        btnLangToggle = findViewById(R.id.btnLangToggle)
        LangManager.applyToView(findViewById(android.R.id.content))

        panels = listOf(
            findViewById(R.id.panelLevel),
            findViewById(R.id.panelCompass),
            findViewById(R.id.panelLight),
            findViewById(R.id.panelVibration),
            findViewById(R.id.panelBarometer),
            findViewById(R.id.panelNoise),
            findViewById(R.id.panelTorch),
            findViewById(R.id.panelRuler),
            findViewById(R.id.panelScrew),
            findViewById(R.id.panelSpeaker),
            findViewById(R.id.panelLed),
            findViewById(R.id.panelTimer),
            findViewById(R.id.panelSpeed),
            findViewById(R.id.panelCounter),
            findViewById(R.id.panelRandom),
            findViewById(R.id.panelDevice),
            findViewById(R.id.panelProtractor),
            findViewById(R.id.panelMetronome),
            findViewById(R.id.panelColorPicker)
        )

        bubbleLevelView = findViewById(R.id.bubbleLevelView)
        btnLevelFlat = findViewById(R.id.btnLevelFlat)
        btnLevelSideH = findViewById(R.id.btnLevelSideH)
        btnLevelSideV = findViewById(R.id.btnLevelSideV)
        fun setLevelMode(mode: Int) {
            levelMode = mode
            bubbleLevelView.levelMode = mode
            val acc = ContextCompat.getColor(this, R.color.accent)
            val sec = ContextCompat.getColor(this, R.color.btn_secondary)
            btnLevelFlat.setBackgroundColor(if (mode == 0) acc else sec)
            btnLevelSideH.setBackgroundColor(if (mode == 1) acc else sec)
            btnLevelSideV.setBackgroundColor(if (mode == 2) acc else sec)
            smoothEdgeDeg = 0f
            buzzClick(light = true)
        }
        btnLevelFlat.setOnClickListener { setLevelMode(0) }
        btnLevelSideH.setOnClickListener { setLevelMode(1) }
        btnLevelSideV.setOnClickListener { setLevelMode(2) }
        tvAngleX = findViewById(R.id.tvAngleX)
        tvAngleY = findViewById(R.id.tvAngleY)
        tvLevelStatus = findViewById(R.id.tvLevelStatus)

        compassView = findViewById(R.id.compassView)
        tvCompassHeading = findViewById(R.id.tvCompassHeading)
        tvCompassAccuracy = findViewById(R.id.tvCompassAccuracy)
        tvMagneticValue = findViewById(R.id.tvMagneticValue)
        cardCompassCoords = findViewById(R.id.cardCompassCoords)
        tvCompassCoords = findViewById(R.id.tvCompassCoords)
        tvCompassGpsAcc = findViewById(R.id.tvCompassGpsAcc)
        tvCompassCoordsHint = findViewById(R.id.tvCompassCoordsHint)
        cardCompassCoords.setOnClickListener {
            buzzClick(light = true)
            val loc = lastCompassLocation
            if (loc != null) {
                val raw = String.format(Locale.US, "%.6f, %.6f", loc.latitude, loc.longitude)
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Coordinates", raw))
                Toast.makeText(
                    this,
                    if (LangManager.isEnglish) "Copied: $raw" else "Đã sao chép: $raw",
                    Toast.LENGTH_SHORT
                ).show()
            } else if (!hasLocationPermission()) {
                locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            } else {
                startCompassGps()
            }
        }
        progressMagnetic = findViewById(R.id.progressMagnetic)
        tvMagneticHint = findViewById(R.id.tvMagneticHint)

        tvLuxValue = findViewById(R.id.tvLuxValue)
        progressLux = findViewById(R.id.progressLux)
        tvLuxLabel = findViewById(R.id.tvLuxLabel)

        vibrationGraphView = findViewById(R.id.vibrationGraphView)
        tvVibCurrent = findViewById(R.id.tvVibCurrent)
        tvVibPeak = findViewById(R.id.tvVibPeak)
        tvVibStatus = findViewById(R.id.tvVibStatus)
        btnPauseVib = findViewById(R.id.btnPauseVib)

        tvPressureValue = findViewById(R.id.tvPressureValue)
        tvBaroStatus = findViewById(R.id.tvBaroStatus)
        tvAltitudeAbs = findViewById(R.id.tvAltitudeAbs)
        tvAltitudeRel = findViewById(R.id.tvAltitudeRel)
        btnZeroAltitude = findViewById(R.id.btnZeroAltitude)
        btnResetAltitude = findViewById(R.id.btnResetAltitude)

        tvDbValue = findViewById(R.id.tvDbValue)
        noiseGraphView = findViewById(R.id.noiseGraphView)
        noiseGraphView.setFixedScale(100f)
        noiseGraphView.setAccentColor("#06B6D4")
        progressDb = findViewById(R.id.progressDb)
        tvDbLabel = findViewById(R.id.tvDbLabel)
        tvPitchHz = findViewById(R.id.tvPitchHz)
        tvPitchNote = findViewById(R.id.tvPitchNote)
        tvPitchNotePeak = findViewById(R.id.tvPitchNotePeak)
        btnNoiseRecordWav = findViewById(R.id.btnNoiseRecordWav)
        tvNoiseRecStatus = findViewById(R.id.tvNoiseRecStatus)
        btnDbAutoCal = findViewById(R.id.btnDbAutoCal)
        tvDbAvg = findViewById(R.id.tvDbAvg)
        tvDbPeak = findViewById(R.id.tvDbPeak)
        tvDbCalOffset = findViewById(R.id.tvDbCalOffset)
        seekDbCalibration = findViewById(R.id.seekDbCalibration)
        btnToggleMic = findViewById(R.id.btnToggleMic)

        seekDbCalibration.progress = dbCalOffset + 15
        tvDbCalOffset.text = if (dbCalOffset >= 0) "+$dbCalOffset dB" else "$dbCalOffset dB"

        btnTorchToggle = findViewById(R.id.btnTorchToggle)
        btnSosToggle = findViewById(R.id.btnSosToggle)
        etMorseInput = findViewById(R.id.etMorseInput)
        tvMorsePreview = findViewById(R.id.tvMorsePreview)
        btnSendMorse = findViewById(R.id.btnSendMorse)
        btnMorseModeFlash = findViewById(R.id.btnMorseModeFlash)
        btnMorseModeBeep = findViewById(R.id.btnMorseModeBeep)
        btnMorseModeVibrate = findViewById(R.id.btnMorseModeVibrate)
        tvMetroTempoName = findViewById(R.id.tvMetroTempoName)
        tvMetroBpm = findViewById(R.id.tvMetroBpm)
        layoutMetroBeats = findViewById(R.id.layoutMetroBeats)
        seekMetroBpm = findViewById(R.id.seekMetroBpm)
        etMetroBpm = findViewById(R.id.etMetroBpm)
        btnMetroToggle = findViewById(R.id.btnMetroToggle)
        btnMetroSound = findViewById(R.id.btnMetroSound)
        btnMetroVibrate = findViewById(R.id.btnMetroVibrate)
        colorCameraTexture = findViewById(R.id.colorCameraTexture)
        btnColorCameraToggle = findViewById(R.id.btnColorCameraToggle)
        btnColorHold = findViewById(R.id.btnColorHold)
        viewColorSwatchMain = findViewById(R.id.viewColorSwatchMain)
        tvColorHex = findViewById(R.id.tvColorHex)
        tvColorRgbHsl = findViewById(R.id.tvColorRgbHsl)
        etColorHexInput = findViewById(R.id.etColorHexInput)
        layoutColorHarmonies = findViewById(R.id.layoutColorHarmonies)
        btnMorseTabMain = findViewById(R.id.btnMorseTabMain)
        btnMorseTabLib = findViewById(R.id.btnMorseTabLib)
        morseSubMain = findViewById(R.id.morseSubMain)
        morseSubLib = findViewById(R.id.morseSubLib)
        btnMorseListen = findViewById(R.id.btnMorseListen)
        btnMorseDecodeClear = findViewById(R.id.btnMorseDecodeClear)
        tvMorseListenStatus = findViewById(R.id.tvMorseListenStatus)
        tvMorseDecodedRaw = findViewById(R.id.tvMorseDecodedRaw)
        tvMorseDecodedText = findViewById(R.id.tvMorseDecodedText)

        screwGaugeView = findViewById(R.id.screwGaugeView)
        tvScrewSpec = findViewById(R.id.tvScrewSpec)
        seekScrewMm = findViewById(R.id.seekScrewMm)

        tvToneFreq = findViewById(R.id.tvToneFreq)
        seekToneFreq = findViewById(R.id.seekToneFreq)
        btnSpeakerLeft = findViewById(R.id.btnSpeakerLeft)
        btnSpeakerBoth = findViewById(R.id.btnSpeakerBoth)
        btnSpeakerRight = findViewById(R.id.btnSpeakerRight)
        btnToggleTone = findViewById(R.id.btnToggleTone)
        btnWaterEject = findViewById(R.id.btnWaterEject)

        etLedText = findViewById(R.id.etLedText)
        tvLedSpeedLabel = findViewById(R.id.tvLedSpeedLabel)
        seekLedSpeed = findViewById(R.id.seekLedSpeed)

        btnSubCube = findViewById(R.id.btnSubCube)
        btnSubF1 = findViewById(R.id.btnSubF1)
        btnSubChess = findViewById(R.id.btnSubChess)
        subPanelCube = findViewById(R.id.subPanelCube)
        subPanelF1 = findViewById(R.id.subPanelF1)
        subPanelChess = findViewById(R.id.subPanelChess)
        cubeTouchPad = findViewById(R.id.cubeTouchPad)
        tvCubeTime = findViewById(R.id.tvCubeTime)
        tvCubeHint = findViewById(R.id.tvCubeHint)
        tvCubeBest = findViewById(R.id.tvCubeBest)
        tvCubeAo5 = findViewById(R.id.tvCubeAo5)
        tvCubeRecent = findViewById(R.id.tvCubeRecent)

        f1TouchPad = findViewById(R.id.f1TouchPad)
        f1Lights = listOf(
            findViewById(R.id.f1Light1),
            findViewById(R.id.f1Light2),
            findViewById(R.id.f1Light3),
            findViewById(R.id.f1Light4),
            findViewById(R.id.f1Light5)
        )
        tvF1Result = findViewById(R.id.tvF1Result)
        tvF1Hint = findViewById(R.id.tvF1Hint)
        tvF1Best = findViewById(R.id.tvF1Best)
        btnF1SrcLights = findViewById(R.id.btnF1SrcLights)
        btnF1SrcAudio = findViewById(R.id.btnF1SrcAudio)
        btnF1SrcDots = findViewById(R.id.btnF1SrcDots)
        layoutF1Classic = findViewById(R.id.layoutF1Classic)
        cardF1DotsMenu = findViewById(R.id.cardF1DotsMenu)
        cardF1DotsLast = findViewById(R.id.cardF1DotsLast)
        tvDotsLastBadge = findViewById(R.id.tvDotsLastBadge)
        tvDotsLastMain = findViewById(R.id.tvDotsLastMain)
        tvDotsLastMeta = findViewById(R.id.tvDotsLastMeta)
        btnDotsDiffEasy = findViewById(R.id.btnDotsDiffEasy)
        btnDotsDiffMed = findViewById(R.id.btnDotsDiffMed)
        btnDotsDiffHard = findViewById(R.id.btnDotsDiffHard)
        tvDotsDiffDesc = findViewById(R.id.tvDotsDiffDesc)
        btnDotsMode20 = findViewById(R.id.btnDotsMode20)
        btnDotsMode30 = findViewById(R.id.btnDotsMode30)
        btnDotsStart = findViewById(R.id.btnDotsStart)
        tvDotsPb20Easy = findViewById(R.id.tvDotsPb20Easy)
        tvDotsPb20Med = findViewById(R.id.tvDotsPb20Med)
        tvDotsPb20Hard = findViewById(R.id.tvDotsPb20Hard)
        tvDotsPb30Easy = findViewById(R.id.tvDotsPb30Easy)
        tvDotsPb30Med = findViewById(R.id.tvDotsPb30Med)
        tvDotsPb30Hard = findViewById(R.id.tvDotsPb30Hard)
        tvDotsRecentList = findViewById(R.id.tvDotsRecentList)
        dotsDiff = prefs.getInt("reflex_dots_diff", 1)
        dotsTimed = prefs.getBoolean("reflex_dots_timed", false)
        btnF1TrigTap = findViewById(R.id.btnF1TrigTap)
        btnF1TrigHold = findViewById(R.id.btnF1TrigHold)
        cardF1CustomAudio = findViewById(R.id.cardF1CustomAudio)
        tvF1AudioStatus = findViewById(R.id.tvF1AudioStatus)
        btnF1Record = findViewById(R.id.btnF1Record)
        btnF1PickAudio = findViewById(R.id.btnF1PickAudio)
        btnF1PreviewAudio = findViewById(R.id.btnF1PreviewAudio)
        if (f1BestMs != Long.MAX_VALUE) tvF1Best.text = "$f1BestMs ms"

        etChessMinutes = findViewById(R.id.etChessMinutes)
        etChessInc = findViewById(R.id.etChessInc)

        tvSpeedValue = findViewById(R.id.tvSpeedValue)
        tvSpeedUnit = findViewById(R.id.tvSpeedUnit)
        btnSpeedKmh = findViewById(R.id.btnSpeedKmh)
        btnSpeedMs = findViewById(R.id.btnSpeedMs)
        btnSpeedMph = findViewById(R.id.btnSpeedMph)
        tvSpeedMax = findViewById(R.id.tvSpeedMax)
        tvSpeedAvg = findViewById(R.id.tvSpeedAvg)
        tvSpeedDist = findViewById(R.id.tvSpeedDist)
        tvSpeedAcc = findViewById(R.id.tvSpeedAcc)
        tvSpeedCoords = findViewById(R.id.tvSpeedCoords)
        tvSpeedStatus = findViewById(R.id.tvSpeedStatus)
        btnSpeedToggle = findViewById(R.id.btnSpeedToggle)
        btnSpeedReset = findViewById(R.id.btnSpeedReset)
        cbSpeedBackground = findViewById(R.id.cbSpeedBackground)

        tvCounterValue = findViewById(R.id.tvCounterValue)
        btnStep1 = findViewById(R.id.btnStep1)
        btnStep5 = findViewById(R.id.btnStep5)
        btnStep10 = findViewById(R.id.btnStep10)
        btnCounterPlus = findViewById(R.id.btnCounterPlus)
        btnCounterMinus = findViewById(R.id.btnCounterMinus)
        btnCounterReset = findViewById(R.id.btnCounterReset)

        btnSubCoin = findViewById(R.id.btnSubCoin)
        btnSubDice = findViewById(R.id.btnSubDice)
        btnSubNumber = findViewById(R.id.btnSubNumber)
        subPanelCoin = findViewById(R.id.subPanelCoin)
        subPanelDice = findViewById(R.id.subPanelDice)
        subPanelNumber = findViewById(R.id.subPanelNumber)

        tvCoinResult = findViewById(R.id.tvCoinResult)
        tvCoinStats = findViewById(R.id.tvCoinStats)
        btnFlipCoin = findViewById(R.id.btnFlipCoin)
        btnResetCoin = findViewById(R.id.btnResetCoin)

        diceCountBtns = listOf(
            findViewById(R.id.btnDice1),
            findViewById(R.id.btnDice2),
            findViewById(R.id.btnDice3),
            findViewById(R.id.btnDice4),
            findViewById(R.id.btnDice5),
            findViewById(R.id.btnDice6)
        )
        tvDiceFaces = findViewById(R.id.tvDiceFaces)
        tvDiceDetail = findViewById(R.id.tvDiceDetail)
        tvDiceTotal = findViewById(R.id.tvDiceTotal)
        btnRollDice = findViewById(R.id.btnRollDice)

        etRandMin = findViewById(R.id.etRandMin)
        etRandMax = findViewById(R.id.etRandMax)
        cbNoRepeat = findViewById(R.id.cbNoRepeat)
        tvRandNumber = findViewById(R.id.tvRandNumber)
        tvRandHistory = findViewById(R.id.tvRandHistory)
        btnPickNumber = findViewById(R.id.btnPickNumber)
        btnResetNumber = findViewById(R.id.btnResetNumber)

        tvDeviceSpecs = findViewById(R.id.tvDeviceSpecs)
        tvSensorList = findViewById(R.id.tvSensorList)
    }

    private fun setupBarometerAvailability() {
        if (pressureSensor == null) {
            tvPressureValue.text = LangManager.tr("Không có")
            tvPressureValue.textSize = 28f
            tvBaroStatus.text = LangManager.tr("Thiết bị này không trang bị cảm biến áp suất (Barometer).\nTính năng tự bật trên các dòng máy có phần cứng này.")
            btnZeroAltitude.isEnabled = false
            btnResetAltitude.isEnabled = false
        } else {
            tvBaroStatus.text = LangManager.tr("Sẵn sàng — đi thang máy hoặc lên dốc để xem độ cao đổi")
        }
    }

    private fun setupCompassAvailability() {
        val hasCompass = rotationVectorSensor != null || (accelSensor != null && magSensor != null)
        if (!hasCompass) {
            tvCompassHeading.text = LangManager.tr("Không có")
            tvCompassAccuracy.text = LangManager.tr("Thiết bị không trang bị cảm biến la bàn / từ trường")
            tvMagneticHint.text = LangManager.tr("Tính năng tự động hoạt động trên máy có cảm biến từ trường.")
        }
    }

    private fun setupTabsAndButtons() {
        btnHomeBack.setOnClickListener {
            buzzClick(light = true)
            showHome()
        }
        val homeCardMap = listOf(
            R.id.cardLevel to 0,
            R.id.cardCompass to 1,
            R.id.cardLight to 2,
            R.id.cardVibration to 3,
            R.id.cardBarometer to 4,
            R.id.cardNoise to 5,
            R.id.cardTorch to 6,
            R.id.cardRuler to 7,
            R.id.cardScrew to 8,
            R.id.cardSpeaker to 9,
            R.id.cardLed to 10,
            R.id.cardTimer to 11,
            R.id.cardSpeed to 12,
            R.id.cardCounter to 13,
            R.id.cardRandom to 14,
            R.id.cardDevice to 15,
            R.id.cardProtractor to 16,
            R.id.cardMetronome to 17,
            R.id.cardColorPicker to 18
        )
        homeCardMap.forEach { (cardId, tabIdx) ->
            findViewById<View>(cardId).setOnClickListener {
                buzzClick(light = true)
                selectTab(tabIdx)
            }
        }
        findViewById<View>(R.id.cardBattery).setOnClickListener {
            buzzClick(light = true)
            startActivity(Intent(this, BatteryActivity::class.java))
        }
        findViewById<View>(R.id.cardScreenTest).setOnClickListener {
            buzzClick(light = true)
            startActivity(Intent(this, ScreenTestActivity::class.java))
        }
        btnProtBase.setOnClickListener {
            buzzClick(false)
            when {
                protBaseAngle == null -> {
                    protBaseAngle = protractorView.getCurrentAngle()
                    protLocked = false
                    protractorView.setBaseAngle(protBaseAngle)
                    tvProtBaseVal.text = String.format(Locale.getDefault(), "%.1f°", protBaseAngle)
                    tvProtDelta.text = String.format(Locale.getDefault(), "%.1f°", protractorView.getDeltaAngle())
                    btnProtBase.text = LangManager.tr("Đo & Giữ")
                    btnProtBase.setBackgroundColor(ContextCompat.getColor(this, R.color.accent_cyan))
                    tvProtHint.text = LangManager.tr(String.format(Locale.getDefault(), "Đã chốt mốc 0° (%.1f°) • Xoay máy rồi bấm Đo & Giữ", protBaseAngle))
                }
                !protLocked -> {
                    protLocked = true
                    btnProtBase.text = LangManager.tr("Đo tiếp")
                    btnProtBase.setBackgroundColor(ContextCompat.getColor(this, R.color.warn))
                    tvProtHint.text = LangManager.tr(String.format(Locale.getDefault(), "Đã giữ kết quả: Δα = %.1f° • Bấm Đo tiếp để mở khóa", protractorView.getDeltaAngle()))
                }
                else -> {
                    protLocked = false
                    btnProtBase.text = LangManager.tr("Đo & Giữ")
                    btnProtBase.setBackgroundColor(ContextCompat.getColor(this, R.color.accent_cyan))
                    tvProtHint.text = LangManager.tr("Đang tiếp tục đo góc • Bấm Đo & Giữ để khóa kết quả")
                }
            }
        }
        protractorView.onAngleChanged = { deg ->
            tvProtCur.text = String.format(Locale.getDefault(), "%.1f°", deg)
            tvProtDelta.text = String.format(Locale.getDefault(), "%.1f°", protractorView.getDeltaAngle())
        }
        btnProtReset.setOnClickListener {
            buzzClick(true)
            protBaseAngle = null
            protLocked = false
            protractorView.setBaseAngle(null)
            protractorView.setAngleDirect(0f)
            tvProtBaseVal.text = "--"
            tvProtDelta.text = "0.0°"
            btnProtBase.text = LangManager.tr("Chốt mốc 0°")
            btnProtBase.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            tvProtHint.text = LangManager.tr("Kéo kim 360° hoặc xoay máy — bấm Chốt mốc 0° để đo góc")
        }
        btnApplyFreq.setOnClickListener {
            buzzClick(true)
            val hz = etToneFreq.text.toString().toIntOrNull()
            if (hz == null || hz !in 100..4000) {
                Toast.makeText(this, LangManager.tr("Nhập tần số từ 100 đến 4000 Hz"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            seekToneFreq.progress = hz - 100
            currentToneFreq = hz.toDouble()
            tvToneFreq.text = "$hz Hz"
        }

        val freqPresets = listOf(
            R.id.btnFreq100 to 100,
            R.id.btnFreq165 to 165,
            R.id.btnFreq440 to 440,
            R.id.btnFreq1000 to 1000,
            R.id.btnFreq2000 to 2000,
            R.id.btnFreq4000 to 4000
        )
        freqPresets.forEach { (id, hz) ->
            findViewById<MaterialButton>(id).setOnClickListener {
                buzzClick(true)
                etToneFreq.setText(hz.toString())
                seekToneFreq.progress = hz - 100
                currentToneFreq = hz.toDouble()
                tvToneFreq.text = "$hz Hz"
            }
        }

        setupV5Tools()
        setupMetronomeAndColorPicker()
        findViewById<LinearLayout>(R.id.cardPhysics).setOnClickListener {
            buzzClick(true)
            startActivity(Intent(this, PhysicsActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardElectricity).setOnClickListener {
            buzzClick(true)
            startActivity(Intent(this, ElectricityActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardMechanics).setOnClickListener {
            buzzClick(true)
            startActivity(Intent(this, MechanicsActivity::class.java))
        }

        updateLangToggleLabel()
        btnLangToggle.setOnClickListener {
            buzzClick(light = true)
            if (panelHome.visibility == View.VISIBLE) {
                savedHomeScrollY = mainScrollView.scrollY
            }
            LangManager.toggle(this)
            recreate()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }

        updateThemeToggleIcon()
        btnThemeToggle.setOnClickListener {
            buzzClick(light = true)
            if (panelHome.visibility == View.VISIBLE) {
                savedHomeScrollY = mainScrollView.scrollY
            }
            isDarkMode = !isDarkMode
            updateThemeToggleIcon()
            prefs.edit().putBoolean("is_dark_mode", isDarkMode).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (isDarkMode) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }

        findViewById<View>(R.id.btnSettings)?.setOnClickListener {
            buzzClick(light = true)
            showSettingsDialog()
        }

        // Level
        findViewById<MaterialButton>(R.id.btnCalibrateLevel).setOnClickListener {
            offsetXDeg = rawXDeg
            offsetYDeg = rawYDeg
            prefs.edit().putFloat("offset_x", offsetXDeg).putFloat("offset_y", offsetYDeg).apply()
            buzzClick(light = false)
        }
        findViewById<MaterialButton>(R.id.btnResetCalibrate).setOnClickListener {
            offsetXDeg = 0f
            offsetYDeg = 0f
            prefs.edit().remove("offset_x").remove("offset_y").apply()
            buzzClick(light = true)
        }

        // Vibration
        btnPauseVib.setOnClickListener {
            isVibPaused = !isVibPaused
            btnPauseVib.text = if (isVibPaused) LangManager.tr("Tiếp tục") else LangManager.tr("Tạm dừng")
            tvVibStatus.text = if (isVibPaused) LangManager.tr("Đã tạm dừng đồ thị") else LangManager.tr("Đang theo dõi...")
            buzzClick(light = true)
        }
        findViewById<MaterialButton>(R.id.btnResetVib).setOnClickListener {
            peakVibration = 0f
            vibrationGraphView.clear()
            tvVibPeak.text = "0.00 m/s²"
            tvVibCurrent.text = "0.00 m/s²"
            tvVibStatus.text = LangManager.tr("Đã đặt lại đồ thị")
            buzzClick(light = true)
        }

        // Barometer
        btnZeroAltitude.setOnClickListener {
            if (!hasPressureReading) return@setOnClickListener
            buzzClick(light = false)
            when {
                baseAltitude == null -> {
                    baseAltitude = lastAltitudeAbs
                    baroLocked = false
                    tvAltitudeRel.text = "0.0 m"
                    btnZeroAltitude.text = LangManager.tr("Đo & Giữ")
                    btnZeroAltitude.setBackgroundColor(ContextCompat.getColor(this, R.color.accent_cyan))
                    tvBaroStatus.text = LangManager.tr("Đã chốt mốc 0 m • Di chuyển rồi bấm Đo & Giữ")
                }
                !baroLocked -> {
                    baroLocked = true
                    btnZeroAltitude.text = LangManager.tr("Đo tiếp")
                    btnZeroAltitude.setBackgroundColor(ContextCompat.getColor(this, R.color.warn))
                    tvBaroStatus.text = LangManager.tr("Đã giữ kết quả đo • Bấm Đo tiếp để tiếp tục cập nhật")
                }
                else -> {
                    baroLocked = false
                    btnZeroAltitude.text = LangManager.tr("Đo & Giữ")
                    btnZeroAltitude.setBackgroundColor(ContextCompat.getColor(this, R.color.accent_cyan))
                    tvBaroStatus.text = LangManager.tr("Đang đo chênh lệch từ mốc 0 m")
                }
            }
        }
        btnResetAltitude.setOnClickListener {
            baseAltitude = null
            baroLocked = false
            tvAltitudeRel.text = "0.0 m"
            btnZeroAltitude.text = LangManager.tr("Đặt mốc 0 m")
            btnZeroAltitude.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            if (pressureSensor != null) {
                tvBaroStatus.text = LangManager.tr("Sẵn sàng — đi thang máy hoặc lên dốc để xem độ cao đổi")
            }
            buzzClick(light = true)
        }

        // Noise
        seekDbCalibration.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                dbCalOffset = progress - 15
                tvDbCalOffset.text = if (dbCalOffset >= 0) "+$dbCalOffset dB" else "$dbCalOffset dB"
                prefs.edit().putInt("db_cal_offset", dbCalOffset).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        btnToggleMic.setOnClickListener {
            buzzClick(light = true)
            if (isMeasuringDb) {
                isMeasuringDb = false
                updateDbMeasureButtonUi()
                stopMicIfIdle()
            } else {
                val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    isMeasuringDb = true
                    updateDbMeasureButtonUi()
                    startNoiseMeter()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        findViewById<MaterialButton>(R.id.btnResetDb).setOnClickListener {
            dbSum = 0.0
            dbCount = 0
            dbPeak = 0.0
            peakPitchHz = 0.0
            peakPitchNote = "--"
            tvPitchNotePeak.text = LangManager.tr("Đỉnh nốt: --")
            smoothDb = 0.0
            noiseGraphView.clear()
            tvDbAvg.text = "-- dB"
            tvDbPeak.text = "-- dB"
            tvDbValue.text = "--"
            progressDb.progress = 0
            buzzClick(light = true)
        }

        // Torch / Morse
        btnTorchToggle.setOnClickListener {
            buzzClick(light = false)
            stopBlinkLoop()
            setTorch(!isTorchOn)
        }
        btnSosToggle.setOnClickListener {
            buzzClick(light = false)
            if (isBlinking) {
                stopBlinkLoop()
                setTorch(false)
            } else {
                startMorsePattern("SOS", loop = true)
            }
        }
        btnMorseTabMain.setOnClickListener {
            buzzClick(true)
            morseSubMain.visibility = View.VISIBLE
            morseSubLib.visibility = View.GONE
            btnMorseTabMain.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            btnMorseTabMain.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            btnMorseTabLib.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            btnMorseTabLib.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        }
        btnMorseTabLib.setOnClickListener {
            buzzClick(true)
            stopMorseListener()
            morseSubMain.visibility = View.GONE
            morseSubLib.visibility = View.VISIBLE
            btnMorseTabMain.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            btnMorseTabMain.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            btnMorseTabLib.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            btnMorseTabLib.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        }
        btnMorseListen.setOnClickListener {
            buzzClick(false)
            if (isMorseListening) {
                stopMorseListener()
            } else {
                val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    startMorseListener()
                } else {
                    pendingMorseListen = true
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        btnMorseDecodeClear.setOnClickListener {
            buzzClick(true)
            morseCurrentLetter.clear()
            morseDecodedRaw.clear()
            morseDecodedText.clear()
            tvMorseDecodedRaw.text = LangManager.tr("Tín hiệu: --")
            tvMorseDecodedText.text = LangManager.tr("Dịch: --")
        }
        fun refreshMorseModeButtons() {
            val activeBg = ContextCompat.getColor(this, R.color.accent)
            val inactiveBg = ContextCompat.getColor(this, R.color.btn_secondary)
            val activeText = ContextCompat.getColor(this, R.color.text_primary)
            val inactiveText = ContextCompat.getColor(this, R.color.text_secondary)

            btnMorseModeFlash.setBackgroundColor(if (morseUseFlash) activeBg else inactiveBg)
            btnMorseModeFlash.setTextColor(if (morseUseFlash) activeText else inactiveText)

            btnMorseModeBeep.setBackgroundColor(if (morseUseBeep) activeBg else inactiveBg)
            btnMorseModeBeep.setTextColor(if (morseUseBeep) activeText else inactiveText)

            btnMorseModeVibrate.setBackgroundColor(if (morseUseVibrate) activeBg else inactiveBg)
            btnMorseModeVibrate.setTextColor(if (morseUseVibrate) activeText else inactiveText)
        }
        refreshMorseModeButtons()
        btnMorseModeFlash.setOnClickListener {
            buzzClick(true)
            morseUseFlash = !morseUseFlash
            refreshMorseModeButtons()
        }
        btnMorseModeBeep.setOnClickListener {
            buzzClick(true)
            morseUseBeep = !morseUseBeep
            refreshMorseModeButtons()
        }
        btnMorseModeVibrate.setOnClickListener {
            buzzClick(true)
            morseUseVibrate = !morseUseVibrate
            refreshMorseModeButtons()
        }
        fun updateMorsePreviewText() {
            val raw = etMorseInput.text?.toString()?.trim()?.uppercase(Locale.US).orEmpty()
            if (raw.isEmpty()) {
                tvMorsePreview.text = LangManager.tr("Mã Morse sẽ hiện ở đây")
            } else {
                val enc = encodeMorse(raw)
                tvMorsePreview.text = enc.ifEmpty { LangManager.tr("Không có ký tự hợp lệ (dùng A-Z, 0-9)") }
            }
        }
        etMorseInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { updateMorsePreviewText() }
        })
        updateMorsePreviewText()

        btnSendMorse.setOnClickListener {
            buzzClick(light = true)
            val text = etMorseInput.text.toString().trim().uppercase(Locale.US)
            if (text.isEmpty()) {
                Toast.makeText(this, LangManager.tr("Nhập chữ cần phát mã Morse trước nhé"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (isBlinking) {
                stopBlinkLoop()
                setTorch(false)
            } else {
                startMorsePattern(text, loop = false)
            }
        }

        // Screw Gauge (M2..M12 + custom 1.0..25.0 mm)
        val screwPresets = listOf(
            Triple(R.id.btnM2, 2.0f, LangManager.tr("M2 • Ø2.0 • Ren 0.4 • Cờ-lê 4 mm")),
            Triple(R.id.btnM25, 2.5f, LangManager.tr("M2.5 • Ø2.5 • Ren 0.45 • Cờ-lê 5 mm")),
            Triple(R.id.btnM3, 3.0f, LangManager.tr("M3 • Ø3.0 • Ren 0.5 • Cờ-lê 5.5 mm")),
            Triple(R.id.btnM4, 4.0f, LangManager.tr("M4 • Ø4.0 • Ren 0.7 • Cờ-lê 7 mm")),
            Triple(R.id.btnM5, 5.0f, LangManager.tr("M5 • Ø5.0 • Ren 0.8 • Cờ-lê 8 mm")),
            Triple(R.id.btnM6, 6.0f, LangManager.tr("M6 • Ø6.0 • Ren 1.0 • Cờ-lê 10 mm")),
            Triple(R.id.btnM8, 8.0f, LangManager.tr("M8 • Ø8.0 • Ren 1.25 • Cờ-lê 13 mm")),
            Triple(R.id.btnM10, 10.0f, LangManager.tr("M10 • Ø10.0 • Ren 1.5 • Cờ-lê 17 mm")),
            Triple(R.id.btnM12, 12.0f, LangManager.tr("M12 • Ø12.0 • Ren 1.75 • Cờ-lê 19 mm"))
        )
        val activeBtnBg = ContextCompat.getColor(this, R.color.accent)
        val inactiveBtnBg = ContextCompat.getColor(this, R.color.btn_secondary)

        fun highlightScrewButton(selectedId: Int) {
            screwPresets.forEach { (id, _, _) ->
                findViewById<MaterialButton>(id).setBackgroundColor(
                    if (id == selectedId) activeBtnBg else inactiveBtnBg
                )
            }
        }

        screwPresets.forEach { (id, mm, spec) ->
            findViewById<MaterialButton>(id).setOnClickListener {
                buzzClick(light = true)
                screwGaugeView.setGauge(mm, spec.substringBefore(" •"))
                tvScrewSpec.text = spec
                seekScrewMm.progress = ((mm - 1.0f) * 10f).toInt().coerceIn(0, 240)
                highlightScrewButton(id)
            }
        }

        seekScrewMm.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val mm = 1.0f + progress / 10.0f
                val matched = screwPresets.firstOrNull { abs(it.second - mm) < 0.08f }
                if (matched != null) {
                    screwGaugeView.setGauge(matched.second, matched.third.substringBefore(" •"))
                    tvScrewSpec.text = matched.third
                    highlightScrewButton(matched.first)
                } else {
                    screwGaugeView.setGauge(mm, LangManager.tr("Tùy chỉnh"))
                    tvScrewSpec.text = LangManager.tr(String.format(Locale.getDefault(), "Tùy chỉnh • Ø %.1f mm (≈ %.3f inch)", mm, mm / 25.4f))
                    highlightScrewButton(-1)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Speaker / Tone Generator
        seekToneFreq.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                currentToneFreq = (100 + progress).toDouble()
                tvToneFreq.text = "${currentToneFreq.toInt()} Hz"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        btnSpeakerLeft.setOnClickListener { selectSpeakerChannel(-1) }
        btnSpeakerBoth.setOnClickListener { selectSpeakerChannel(0) }
        btnSpeakerRight.setOnClickListener { selectSpeakerChannel(1) }

        btnToggleTone.setOnClickListener {
            buzzClick(light = true)
            if (isTonePlaying) stopTone() else startTone(currentToneFreq)
        }
        btnWaterEject.setOnClickListener {
            buzzClick(light = false)
            if (isTonePlaying && currentToneFreq.toInt() == 165) {
                stopTone()
            } else {
                currentToneFreq = 165.0
                seekToneFreq.progress = 65
                tvToneFreq.text = "165 Hz"
                selectSpeakerChannel(0)
                startTone(165.0)
            }
        }

        // LED Scroller (with active white border indicator)
        ledColorBtns = listOf(
            findViewById<MaterialButton>(R.id.btnLedGreen) to Color.parseColor("#10B981"),
            findViewById<MaterialButton>(R.id.btnLedRed) to Color.parseColor("#EF4444"),
            findViewById<MaterialButton>(R.id.btnLedYellow) to Color.parseColor("#F59E0B"),
            findViewById<MaterialButton>(R.id.btnLedCyan) to Color.parseColor("#06B6D4"),
            findViewById<MaterialButton>(R.id.btnLedWhite) to Color.WHITE
        )
        ledColorBtns.forEach { (btn, color) ->
            btn.setOnClickListener {
                selectedLedColor = color
                updateLedColorBorders(color)
                buzzClick(true)
            }
        }
        updateLedColorBorders(selectedLedColor)

        seekLedSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val label = when {
                    progress < 30 -> LangManager.tr("Chậm")
                    progress < 70 -> LangManager.tr("Vừa")
                    else -> "Nhanh"
                }
                tvLedSpeedLabel.text = LangManager.tr("Tốc độ chạy: $label")
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        findViewById<MaterialButton>(R.id.btnLaunchLed).setOnClickListener {
            val msg = etLedText.text.toString().trim().ifEmpty { "TOOLS" }
            val speed = 160f + seekLedSpeed.progress * 6.5f
            val intent = Intent(this, LedActivity::class.java).apply {
                putExtra("LED_TEXT", msg)
                putExtra("LED_COLOR", selectedLedColor)
                putExtra("LED_SPEED", speed)
            }
            startActivity(intent)
        }

        // Haptic Studio

        // --- TIMER SUB-TABS ---
        btnSubCube.setOnClickListener { selectTimerSub(0) }
        btnSubF1.setOnClickListener { selectTimerSub(1) }
        btnSubChess.setOnClickListener { selectTimerSub(2) }

        // Cube / Speed Timer (hold ~0.45s to arm, release to start, tap to stop)
        cubeTouchPad.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (cubeState == 3) {
                        val elapsedMs = (SystemClock.elapsedRealtimeNanos() - cubeStartNs) / 1_000_000L
                        cubeState = 0
                        timerHandler.removeCallbacks(cubeTickRunnable)
                        tvCubeTime.text = String.format(Locale.getDefault(), "%.3f", elapsedMs / 1000.0)
                        tvCubeTime.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                        tvCubeHint.text = LangManager.tr("Giữ tay ~0.45s để bắt đầu lượt mới")
                        recordCubeSolve(elapsedMs)
                        buzzClick(light = false)
                    } else if (cubeState == 0) {
                        cubeState = 1
                        tvCubeTime.setTextColor(ContextCompat.getColor(this, R.color.danger))
                        tvCubeHint.text = LangManager.tr("Giữ yên tay...")
                        timerHandler.postDelayed(cubeReadyRunnable, 450L)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (cubeState == 1) {
                        timerHandler.removeCallbacks(cubeReadyRunnable)
                        cubeState = 0
                        tvCubeTime.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                        tvCubeHint.text = LangManager.tr("Nhả hơi sớm — giữ ~0.45s đến khi xanh lá nhé")
                    } else if (cubeState == 2) {
                        cubeState = 3
                        cubeStartNs = SystemClock.elapsedRealtimeNanos()
                        tvCubeTime.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                        tvCubeHint.text = LangManager.tr("Chạm bất kỳ đâu trong khung để dừng!")
                        timerHandler.post(cubeTickRunnable)
                    }
                    true
                }
                else -> false
            }
        }

        findViewById<MaterialButton>(R.id.btnCubeClear).setOnClickListener {
            cubeSolvesMs.clear()
            tvCubeBest.text = "--"
            tvCubeAo5.text = "--"
            tvCubeRecent.text = LangManager.tr("Gần đây: Chưa có lượt nào")
            tvCubeTime.text = "0.000"
            buzzClick(light = true)
        }

        // F1 Reaction Lights
        updateF1AudioStatusUi()
        btnF1SrcLights.setOnClickListener {
            buzzClick(true)
            f1SourceMode = 0
            cancelF1Sequence()
            stopF1Recording()
            stopF1MediaPlayer()
            layoutF1Classic.visibility = View.VISIBLE
            cardF1CustomAudio.visibility = View.GONE
            cardF1DotsMenu.visibility = View.GONE
            btnF1SrcLights.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            btnF1SrcAudio.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            btnF1SrcDots.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            updateF1IdleHint()
        }
        btnF1SrcAudio.setOnClickListener {
            buzzClick(true)
            f1SourceMode = 1
            cancelF1Sequence()
            layoutF1Classic.visibility = View.VISIBLE
            cardF1CustomAudio.visibility = View.VISIBLE
            cardF1DotsMenu.visibility = View.GONE
            btnF1SrcLights.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            btnF1SrcAudio.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            btnF1SrcDots.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            updateF1IdleHint()
        }
        btnF1SrcDots.setOnClickListener {
            buzzClick(true)
            f1SourceMode = 2
            cancelF1Sequence()
            stopF1Recording()
            stopF1MediaPlayer()
            layoutF1Classic.visibility = View.GONE
            cardF1DotsMenu.visibility = View.VISIBLE
            btnF1SrcLights.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            btnF1SrcAudio.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            btnF1SrcDots.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            refreshReflexDotsMenu()
        }
        btnDotsDiffEasy.setOnClickListener { buzzClick(true); dotsDiff = 0; prefs.edit().putInt("reflex_dots_diff", 0).apply(); refreshReflexDotsMenu() }
        btnDotsDiffMed.setOnClickListener { buzzClick(true); dotsDiff = 1; prefs.edit().putInt("reflex_dots_diff", 1).apply(); refreshReflexDotsMenu() }
        btnDotsDiffHard.setOnClickListener { buzzClick(true); dotsDiff = 2; prefs.edit().putInt("reflex_dots_diff", 2).apply(); refreshReflexDotsMenu() }
        btnDotsMode20.setOnClickListener { buzzClick(true); dotsTimed = false; prefs.edit().putBoolean("reflex_dots_timed", false).apply(); refreshReflexDotsMenu() }
        btnDotsMode30.setOnClickListener { buzzClick(true); dotsTimed = true; prefs.edit().putBoolean("reflex_dots_timed", true).apply(); refreshReflexDotsMenu() }
        btnDotsStart.setOnClickListener {
            buzzClick(true)
            startActivity(
                Intent(this, ReflexDotsActivity::class.java)
                    .putExtra("difficulty", dotsDiff)
                    .putExtra("mode_timed", dotsTimed)
            )
        }
        btnF1TrigTap.setOnClickListener {
            buzzClick(true)
            f1TriggerMode = 0
            cancelF1Sequence()
            btnF1TrigTap.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            btnF1TrigHold.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            updateF1IdleHint()
        }
        btnF1TrigHold.setOnClickListener {
            buzzClick(true)
            f1TriggerMode = 1
            cancelF1Sequence()
            btnF1TrigTap.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            btnF1TrigHold.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            updateF1IdleHint()
        }
        btnF1Record.setOnClickListener {
            buzzClick(false)
            if (isF1Recording) {
                stopF1Recording()
            } else {
                ensureMicAndStartF1Record()
            }
        }
        btnF1PickAudio.setOnClickListener {
            buzzClick(true)
            stopF1Recording()
            f1AudioPickerLauncher.launch(arrayOf("audio/*"))
        }
        btnF1PreviewAudio.setOnClickListener {
            buzzClick(true)
            playF1CustomAudio()
        }
        f1TouchPad.setOnTouchListener { _, event ->
            if (f1TriggerMode == 0) {
                if (event.action == MotionEvent.ACTION_DOWN) {
                    onF1PadTap()
                    true
                } else {
                    false
                }
            } else {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        if (f1State == 0 || f1State == 3) {
                            startF1Sequence()
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        when (f1State) {
                            1 -> {
                                cancelF1Sequence()
                                f1State = 3
                                tvF1Result.text = LangManager.tr("THẢ SỚM!")
                                tvF1Result.setTextColor(ContextCompat.getColor(this, R.color.danger))
                                tvF1Hint.text = LangManager.tr("Jump Start! Giữ tay để thử lại")
                                buzzClick(light = false)
                            }
                            2 -> completeF1Reaction()
                        }
                        true
                    }
                    else -> false
                }
            }
        }

        // Chess Clock Presets
        val chessPresets = listOf(
            Triple(R.id.btnChess1_0, 1, 0),
            Triple(R.id.btnChess3_2, 3, 2),
            Triple(R.id.btnChess5_0, 5, 0),
            Triple(R.id.btnChess10_0, 10, 0),
            Triple(R.id.btnChess15_10, 15, 10)
        )
        fun syncChessPresetHighlight() {
            val curM = etChessMinutes.text.toString().trim().toIntOrNull()
            val curInc = etChessInc.text.toString().trim().toIntOrNull()
            chessPresets.forEach { (otherId, m, inc) ->
                val active = (curM == m && curInc == inc)
                findViewById<MaterialButton>(otherId).setBackgroundColor(
                    ContextCompat.getColor(this, if (active) R.color.accent else R.color.btn_secondary)
                )
            }
        }
        chessPresets.forEach { (id, m, inc) ->
            findViewById<MaterialButton>(id).setOnClickListener {
                buzzClick(light = true)
                etChessMinutes.setText("$m")
                etChessInc.setText("$inc")
                syncChessPresetHighlight()
            }
        }
        val chessWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { syncChessPresetHighlight() }
        }
        etChessMinutes.addTextChangedListener(chessWatcher)
        etChessInc.addTextChangedListener(chessWatcher)
        syncChessPresetHighlight()
        findViewById<MaterialButton>(R.id.btnStartChess).setOnClickListener {
            val mins = etChessMinutes.text.toString().toIntOrNull()?.coerceIn(1, 180) ?: 5
            val inc = etChessInc.text.toString().toIntOrNull()?.coerceIn(0, 60) ?: 0
            startActivity(Intent(this, ChessClockActivity::class.java).apply {
                putExtra("MINUTES", mins)
                putExtra("INC_SEC", inc)
            })
        }
    }

    private fun selectSpeakerChannel(channel: Int) {
        stereoChannel = channel
        val activeBg = ContextCompat.getColor(this, R.color.accent)
        val inactiveBg = ContextCompat.getColor(this, R.color.btn_secondary)
        val activeText = ContextCompat.getColor(this, R.color.text_primary)
        val inactiveText = ContextCompat.getColor(this, R.color.text_secondary)

        val map = listOf(btnSpeakerLeft to -1, btnSpeakerBoth to 0, btnSpeakerRight to 1)
        for ((btn, ch) in map) {
            btn.setBackgroundColor(if (ch == channel) activeBg else inactiveBg)
            btn.setTextColor(if (ch == channel) activeText else inactiveText)
        }
        applyStereoGain()
    }

    private fun applyStereoGain() {
        val left = if (stereoChannel == 1) 0f else 1f
        val right = if (stereoChannel == -1) 0f else 1f
        audioTrack?.setVolume(1f)
        @Suppress("DEPRECATION")
        audioTrack?.setStereoVolume(left, right)
    }

    private fun updateLedColorBorders(activeColor: Int) {
        val strokePx = (3f * resources.displayMetrics.density).toInt()
        val thinPx = (1f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val primaryRing = ContextCompat.getColor(this, R.color.text_primary)
        ledColorBtns.forEach { (btn, color) ->
            if (color == activeColor) {
                btn.strokeWidth = strokePx
                btn.strokeColor = android.content.res.ColorStateList.valueOf(
                    if (color == Color.WHITE) Color.parseColor("#10B981") else primaryRing
                )
            } else if (color == Color.WHITE && !isDarkMode) {
                btn.strokeWidth = thinPx
                btn.strokeColor = android.content.res.ColorStateList.valueOf(Color.parseColor("#CBD5E1"))
            } else {
                btn.strokeWidth = 0
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::mainScrollView.isInitialized && ::panelHome.isInitialized && panelHome.visibility == View.VISIBLE) {
            savedHomeScrollY = mainScrollView.scrollY
        }
        outState.putInt("saved_home_scroll_y", savedHomeScrollY)
        outState.putInt("saved_current_tab", currentTab)
    }

    private fun updateThemeToggleIcon() {
        btnThemeToggle.setIconResource(if (isDarkMode) R.drawable.ic_sun else R.drawable.ic_moon)
    }

    private fun updateLangToggleLabel() {
        btnLangToggle.text = if (LangManager.isEnglish) "VI" else "EN"
    }

    private fun showHome() {
        if (currentTab == 5) stopNoiseMeter()
        if (currentTab == 6) {
            stopBlinkLoop()
            stopMorseListener()
            setTorch(false)
        }
        if (currentTab == 9) stopTone()
        if (currentTab == 11) {
            cancelF1Sequence()
            stopF1Recording()
            stopF1MediaPlayer()
        }
        if (currentTab == 12 && !speedBackgroundEnabled) stopSpeedTracking()
        if (currentTab == 17) stopMetronome()
        if (currentTab == 18) closeColorCamera()

        currentTab = -1
        sensorManager.unregisterListener(this)
        panels.forEach { it.visibility = View.GONE }
        panelHome.visibility = View.VISIBLE
        btnHomeBack.visibility = View.GONE
        tvHeaderTitle.text = "Tools"
        updatePremiumBadge(isHome = true)
        tvHeaderSubtitle.visibility = View.GONE
        mainScrollView.post {
            mainScrollView.scrollTo(0, savedHomeScrollY)
        }
        animatePanelTransition(panelHome, fromRight = false)
    }

    private fun selectTab(index: Int) {
        if (currentTab == 5 && index != 5) stopNoiseMeter()
        if (currentTab == 6 && index != 6) {
            stopBlinkLoop()
            stopMorseListener()
            setTorch(false)
        }
        if (currentTab == 9 && index != 9) stopTone()
        if (currentTab == 11 && index != 11) {
            cancelF1Sequence()
            stopF1Recording()
            stopF1MediaPlayer()
        }
        if (currentTab == 12 && index != 12 && !speedBackgroundEnabled) stopSpeedTracking()
        if (currentTab == 17 && index != 17) stopMetronome()
        if (currentTab == 18 && index != 18) closeColorCamera()

        if (panelHome.visibility == View.VISIBLE) {
            savedHomeScrollY = mainScrollView.scrollY
        }

        currentTab = index
        panels.forEachIndexed { i, panel ->
            panel.visibility = if (i == index) View.VISIBLE else View.GONE
        }

        updatePremiumBadge(isHome = false)
        tvHeaderTitle.text = LangManager.tr(when (index) {
            0 -> "Cân bằng"
            1 -> "La bàn"
            2 -> "Ánh sáng"
            3 -> "Rung chấn"
            4 -> "Áp suất"
            5 -> "Âm thanh"
            6 -> "Morse"
            7 -> "Thước"
            8 -> "Ốc vít"
            9 -> "Loa"
            10 -> "LED"
            11 -> "Đồng hồ"
            12 -> "Tốc độ"
            13 -> "Đếm lượt"
            14 -> "Ngẫu nhiên"
            15 -> "Thông tin máy"
            16 -> "Thước đo độ"
            17 -> "Đếm nhịp"
            18 -> "Màu sắc"
            else -> "Tools"
        })

        panelHome.visibility = View.GONE
        btnHomeBack.visibility = View.VISIBLE
        tvHeaderSubtitle.visibility = View.GONE

        registerSensorsForActiveTab()
        if (index == 6) {
            val rawM = etMorseInput.text?.toString()?.trim()?.uppercase(Locale.US).orEmpty()
            tvMorsePreview.text = if (rawM.isEmpty()) LangManager.tr("Mã Morse sẽ hiện ở đây") else encodeMorse(rawM).ifEmpty { LangManager.tr("Không có ký tự hợp lệ (dùng A-Z, 0-9)") }
        }
        if (index == 15) updateDeviceInfoPanel()
        mainScrollView.post {
            mainScrollView.scrollTo(0, 0)
        }
        panels.getOrNull(index)?.let { animatePanelTransition(it, fromRight = true) }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return

        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (currentTab != 1) return
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                var azimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                if (azimuth < 0f) azimuth += 360f
                updateSmoothCompass(azimuth)
            }

            Sensor.TYPE_ACCELEROMETER -> {
                for (i in 0..2) {
                    accelValues[i] = accelValues[i] + 0.1f * (event.values[i] - accelValues[i])
                }
                hasAccel = true
                if (currentTab == 0) {
                    handleLevelUpdate(event.values[0], event.values[1], event.values[2])
                } else if (currentTab == 16 && protSensorEnabled && !protLocked) {
                    val rawDeg = Math.toDegrees(atan2(event.values[0].toDouble(), event.values[1].toDouble())).toFloat()
                    protractorView.setAngleFromSensor(rawDeg)
                } else if (currentTab == 1 && rotationVectorSensor == null && hasMag) {
                    handleCompassFallbackUpdate()
                } else if (currentTab == 3 && linearAccelSensor == null) {
                    val mag = sqrt(
                        event.values[0] * event.values[0] +
                            event.values[1] * event.values[1] +
                            event.values[2] * event.values[2]
                    )
                    gravityMag = 0.9f * gravityMag + 0.1f * mag
                    handleVibrationUpdate(abs(mag - gravityMag))
                }
            }

            Sensor.TYPE_MAGNETIC_FIELD -> {
                for (i in 0..2) {
                    magValues[i] = magValues[i] + 0.1f * (event.values[i] - magValues[i])
                }
                hasMag = true
                handleMagneticFieldUpdate(magValues[0], magValues[1], magValues[2])
                if (currentTab == 1 && rotationVectorSensor == null && hasAccel) {
                    handleCompassFallbackUpdate()
                }
            }

            Sensor.TYPE_LIGHT -> handleLightUpdate(event.values[0])

            Sensor.TYPE_LINEAR_ACCELERATION -> {
                val mag = sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]
                )
                handleVibrationUpdate(mag)
            }

            Sensor.TYPE_PRESSURE -> handlePressureUpdate(event.values[0])
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            val (text, colorRes) = when (accuracy) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> LangManager.tr("Độ chính xác: Cao") to R.color.accent
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> LangManager.tr("Độ chính xác: Trung bình") to R.color.text_secondary
                else -> LangManager.tr("Độ chính xác thấp — xoay máy hình số 8 để hiệu chuẩn") to R.color.warn
            }
            tvCompassAccuracy.text = text
            tvCompassAccuracy.setTextColor(ContextCompat.getColor(this, colorRes))
        }
    }

    private fun handleLevelUpdate(ax: Float, ay: Float, az: Float) {
        val xDeg = Math.toDegrees(atan2(ax.toDouble(), sqrt((ay * ay + az * az).toDouble()))).toFloat()
        val yDeg = Math.toDegrees(atan2(ay.toDouble(), sqrt((ax * ax + az * az).toDouble()))).toFloat()
        rawXDeg = xDeg
        rawYDeg = yDeg

        val alpha = 0.14f
        smoothXDeg += alpha * ((xDeg - offsetXDeg) - smoothXDeg)
        smoothYDeg += alpha * ((yDeg - offsetYDeg) - smoothYDeg)

        val dispX = if (abs(smoothXDeg) < 0.08f) 0f else smoothXDeg
        val dispY = if (abs(smoothYDeg) < 0.08f) 0f else smoothYDeg

        val rawEdge = when (levelMode) {
            1 -> Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
            2 -> Math.toDegrees(atan2(ay.toDouble(), ax.toDouble())).toFloat()
            else -> 0f
        }
        val wrappedEdge = when {
            rawEdge > 90f -> rawEdge - 180f
            rawEdge < -90f -> rawEdge + 180f
            else -> rawEdge
        }
        smoothEdgeDeg += alpha * (wrappedEdge - smoothEdgeDeg)
        val dispEdge = if (abs(smoothEdgeDeg) < 0.08f) 0f else smoothEdgeDeg

        val balanced = if (levelMode == 0) {
            abs(smoothXDeg) < 0.8f && abs(smoothYDeg) < 0.8f
        } else {
            abs(smoothEdgeDeg) < 0.8f
        }
        bubbleLevelView.updateAngles(dispX, dispY, balanced, dispEdge)
        if (levelMode == 0) {
            tvAngleX.text = String.format(Locale.getDefault(), "%.1f°", dispX)
            tvAngleY.text = String.format(Locale.getDefault(), "%.1f°", dispY)
        } else {
            tvAngleX.text = String.format(Locale.getDefault(), "%.1f°", dispEdge)
            tvAngleY.text = String.format(Locale.getDefault(), "%.1f°", 90f - abs(dispEdge))
        }

        if (balanced) {
            tvLevelStatus.text = LangManager.tr("Cân bằng chuẩn (0°)")
            tvLevelStatus.setTextColor(ContextCompat.getColor(this, R.color.accent))
            if (!wasBalanced) buzzClick(light = false)
        } else {
            val offsetHint = if (offsetXDeg != 0f || offsetYDeg != 0f) LangManager.tr(" (đang dùng mốc hiệu chuẩn)") else ""
            tvLevelStatus.text = LangManager.tr("Chưa cân bằng$offsetHint")
            tvLevelStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        }
        wasBalanced = balanced
    }

    private fun handleCompassFallbackUpdate() {
        if (!SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magValues)) return
        SensorManager.getOrientation(rotationMatrix, orientationAngles)
        var azimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
        if (azimuth < 0f) azimuth += 360f
        updateSmoothCompass(azimuth)
    }

    private fun updateSmoothCompass(rawAzimuth: Float) {
        if (!isCompassInitialized) {
            smoothAzimuth = rawAzimuth
            isCompassInitialized = true
        } else {
            var diff = rawAzimuth - smoothAzimuth
            if (diff > 180f) diff -= 360f
            if (diff < -180f) diff += 360f
            if (abs(diff) < 0.7f) return
            smoothAzimuth = (smoothAzimuth + 0.08f * diff + 360f) % 360f
        }

        compassView.updateAzimuth(smoothAzimuth)
        val rounded = smoothAzimuth.toInt() % 360
        if (rounded != lastShownCompassDeg) {
            lastShownCompassDeg = rounded
            tvCompassHeading.text = "$rounded° — ${directionLabel(smoothAzimuth)}"
        }
    }

    private fun directionLabel(deg: Float): String = when {
        deg >= 337.5f || deg < 22.5f -> LangManager.tr("Bắc")
        deg < 67.5f -> LangManager.tr("Đông Bắc")
        deg < 112.5f -> LangManager.tr("Đông")
        deg < 157.5f -> LangManager.tr("Đông Nam")
        deg < 202.5f -> LangManager.tr("Nam")
        deg < 247.5f -> LangManager.tr("Tây Nam")
        deg < 292.5f -> LangManager.tr("Tây")
        else -> LangManager.tr("Tây Bắc")
    }

    private fun handleMagneticFieldUpdate(mx: Float, my: Float, mz: Float) {
        val strength = sqrt(mx * mx + my * my + mz * mz)
        tvMagneticValue.text = String.format(Locale.getDefault(), "%.0f µT", strength)
        progressMagnetic.progress = strength.toInt().coerceIn(0, 150)

        when {
            strength >= 80f -> {
                tvMagneticHint.text = LangManager.tr("Phát hiện từ trường mạnh (nam châm / loa / thiết bị điện)!")
                tvMagneticHint.setTextColor(ContextCompat.getColor(this, R.color.danger))
                val now = System.currentTimeMillis()
                if (now - lastEmfBuzzTime > 650L) {
                    lastEmfBuzzTime = now
                    buzzClick(light = false)
                }
            }
            strength >= 60f -> {
                tvMagneticHint.text = LangManager.tr("Từ trường hơi cao hơn mức nền")
                tvMagneticHint.setTextColor(ContextCompat.getColor(this, R.color.warn))
            }
            else -> {
                tvMagneticHint.text = LangManager.tr("Mức nền bình thường (~30–60 µT)")
                tvMagneticHint.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            }
        }
    }

    private fun handleLightUpdate(lux: Float) {
        tvLuxValue.text = String.format(Locale.getDefault(), "%.0f", lux)
        progressLux.progress = lux.toInt().coerceIn(0, 1000)

        val (label, colorRes) = when {
            lux < 50f -> LangManager.tr("Rất tối — hợp phòng ngủ") to R.color.text_secondary
            lux < 250f -> LangManager.tr("Dịu — sinh hoạt nhẹ") to R.color.accent_cyan
            lux < 650f -> LangManager.tr("Đủ sáng — học & làm việc tốt") to R.color.accent
            lux < 2000f -> LangManager.tr("Rất sáng — gần cửa sổ / đèn mạnh") to R.color.warn
            else -> LangManager.tr("Ánh sáng gắt / ngoài trời") to R.color.danger
        }
        tvLuxLabel.text = label
        tvLuxLabel.setTextColor(ContextCompat.getColor(this, colorRes))
    }

    private fun handleVibrationUpdate(magnitude: Float) {
        if (isVibPaused) return
        val filtered = if (magnitude < 0.08f) 0f else magnitude
        if (filtered > peakVibration) peakVibration = filtered

        vibrationGraphView.addSample(filtered)
        tvVibCurrent.text = String.format(Locale.getDefault(), "%.2f m/s²", filtered)
        tvVibPeak.text = String.format(Locale.getDefault(), "%.2f m/s²", peakVibration)

        tvVibStatus.text = when {
            filtered >= 5.0f -> LangManager.tr("Rung rất mạnh")
            filtered >= 1.5f -> LangManager.tr("Rung rõ rệt")
            filtered >= 0.3f -> LangManager.tr("Rung nhẹ")
            else -> LangManager.tr("Yên tĩnh")
        }
    }

    private fun handlePressureUpdate(hpa: Float) {
        if (baroLocked) return
        if (!hasPressureReading) {
            hasPressureReading = true
            smoothedPressureHpa = hpa
            lastDisplayedHpa = -1f
        } else {
            smoothedPressureHpa += 0.10f * (hpa - smoothedPressureHpa)
        }

        val stableHpa = smoothedPressureHpa
        if (lastDisplayedHpa >= 0f && kotlin.math.abs(stableHpa - lastDisplayedHpa) < 0.02f) {
            return
        }
        lastDisplayedHpa = stableHpa

        val altitude = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, stableHpa)
        lastAltitudeAbs = altitude

        tvPressureValue.text = String.format(Locale.getDefault(), "%.1f", stableHpa)
        tvAltitudeAbs.text = String.format(Locale.getDefault(), "%.0f m", altitude)

        baseAltitude?.let { base ->
            val delta = altitude - base
            val sign = if (delta >= 0f) "+" else ""
            tvAltitudeRel.text = String.format(Locale.getDefault(), "%s%.1f m", sign, delta)
        }
    }

    // --- UPGRADED NOISE (DECIBEL) METER ---
    private fun ensureMicPermissionAndStart() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startNoiseMeter() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    @SuppressLint("MissingPermission")
    private fun startNoiseMeter() {
        if (isRecordingNoise) return
        val sampleRate = 44100
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            tvDbLabel.text = LangManager.tr("Micro không sẵn sàng")
            return
        }

        // Ưu tiên UNPROCESSED để tránh One UI tự nén/lọc làm tụt số dB
        val sources = listOf(
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )

        var recorder: AudioRecord? = null
        for (src in sources) {
            try {
                val r = AudioRecord(
                    src,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (r.state == AudioRecord.STATE_INITIALIZED) {
                    recorder = r
                    break
                } else {
                    r.release()
                }
            } catch (_: Exception) {
            }
        }

        if (recorder == null) {
            tvDbLabel.text = LangManager.tr("Không khởi tạo được Micro")
            return
        }

        audioRecord = recorder
        isRecordingNoise = true
        updateDbMeasureButtonUi()

        recorder.startRecording()
        val buffer = ShortArray(minBuf / 2)

        noiseThread = Thread {
            while (isRecordingNoise) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    if (isRecordingNoiseWav) {
                        writePcmToWav(buffer, read)
                    }
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = buffer[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read).coerceAtLeast(1.0)
                    val baseRawDb = (20.0 * log10(rms / 32768.0) + 108.0).coerceIn(10.0, 120.0)
                    if (isAutoCalibratingDb) {
                        synchronized(autoCalSamples) {
                            autoCalSamples.add(baseRawDb)
                            if (autoCalSamples.size >= 22) {
                                val avgBase = autoCalSamples.average()
                                autoCalSamples.clear()
                                isAutoCalibratingDb = false
                                val targetAmbient = 35.0
                                val newOffset = (targetAmbient - avgBase).roundToInt().coerceIn(-15, 15)
                                dbCalOffset = newOffset
                                prefs.edit().putInt("db_cal_offset", dbCalOffset).apply()
                                runOnUiThread {
                                    seekDbCalibration.progress = dbCalOffset + 15
                                    tvDbCalOffset.text = (if (dbCalOffset > 0) "+" else "") + "$dbCalOffset dB"
                                    btnDbAutoCal.text = LangManager.tr("Tự hiệu chỉnh dB (theo độ ồn nền)")
                                    btnDbAutoCal.isEnabled = true
                                    val msg = LangManager.tr("Đã tự hiệu chỉnh: ${if (dbCalOffset > 0) "+" else ""}$dbCalOffset dB")
                                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                                    stopMicIfIdle()
                                }
                            }
                        }
                    }

                    if (isMeasuringDb) {
                        val rawDb = (baseRawDb + dbCalOffset).coerceIn(20.0, 115.0)
                        smoothDb = if (smoothDb == 0.0) rawDb else smoothDb + 0.22 * (rawDb - smoothDb)

                        dbSum += smoothDb
                        dbCount++
                        if (smoothDb > dbPeak) dbPeak = smoothDb
                        val avg = dbSum / dbCount
                        val pitchHz = if (rms > 250.0) detectPitchHz(buffer, read, sampleRate) else -1.0

                        runOnUiThread {
                            if (!isRecordingNoise || !isMeasuringDb) return@runOnUiThread
                            val dbInt = smoothDb.toInt()
                            tvDbValue.text = "$dbInt"
                            progressDb.progress = dbInt.coerceIn(0, 110)
                            noiseGraphView.addSample(smoothDb.toFloat())
                            tvDbAvg.text = String.format(Locale.getDefault(), "%.0f dB", avg)
                            tvDbPeak.text = String.format(Locale.getDefault(), "%.0f dB", dbPeak)
                            if (pitchHz > 0.0) {
                                val noteLabel = freqToNoteName(pitchHz)
                                tvPitchHz.text = String.format(Locale.getDefault(), "%.1f Hz", pitchHz)
                                tvPitchNote.text = LangManager.tr("Nốt: $noteLabel")
                                if (pitchHz > peakPitchHz && smoothDb >= 40.0) {
                                    peakPitchHz = pitchHz
                                    peakPitchNote = noteLabel.substringBefore(" ")
                                    tvPitchNotePeak.text = LangManager.tr(String.format(Locale.getDefault(), "Đỉnh nốt: %s (%.0f Hz)", peakPitchNote, peakPitchHz))
                                }
                            } else {
                                tvPitchHz.text = "-- Hz"
                                tvPitchNote.text = LangManager.tr("Nốt: --")
                            }

                            val (label, colorRes) = when {
                                dbInt < 40 -> LangManager.tr("Yên tĩnh (phòng ngủ / thư viện)") to R.color.accent
                                dbInt < 60 -> LangManager.tr("Vừa phải (văn phòng / nói chuyện)") to R.color.accent_cyan
                                dbInt < 75 -> LangManager.tr("Hơi ồn (quán cà phê / quạt lớn)") to R.color.warn
                                else -> LangManager.tr("Ồn lớn (giao thông / loa mạnh)") to R.color.danger
                            }
                            tvDbLabel.text = label
                            tvDbLabel.setTextColor(ContextCompat.getColor(this, colorRes))
                        }
                    }
                }
            }
        }.apply { start() }
    }

    private fun updateDbMeasureButtonUi() {
        if (!::btnToggleMic.isInitialized) return
        if (isMeasuringDb) {
            btnToggleMic.text = LangManager.tr("Dừng đo")
            btnToggleMic.setBackgroundColor(ContextCompat.getColor(this, R.color.danger))
        } else {
            btnToggleMic.text = LangManager.tr("Bắt đầu đo")
            btnToggleMic.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
        }
    }

    private fun stopMicIfIdle() {
        if (!isMeasuringDb && !isRecordingNoiseWav && !isAutoCalibratingDb) {
            stopNoiseMeter()
        }
    }

    private fun startDbAutoCalibration() {
        synchronized(autoCalSamples) { autoCalSamples.clear() }
        isAutoCalibratingDb = true
        btnDbAutoCal.text = LangManager.tr("Đang lấy mẫu nền (~2s)...")
        btnDbAutoCal.isEnabled = false
        startNoiseMeter()
    }

    private fun stopNoiseMeter() {
        if (isRecordingNoiseWav) stopNoiseWavRecording(saveToStorage = true)
        isMeasuringDb = false
        isAutoCalibratingDb = false
        isRecordingNoise = false
        try { noiseThread?.join(250) } catch (_: Exception) {}
        noiseThread = null
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null

        updateDbMeasureButtonUi()
        if (::btnDbAutoCal.isInitialized) {
            btnDbAutoCal.text = LangManager.tr("Tự hiệu chỉnh dB (theo độ ồn nền)")
            btnDbAutoCal.isEnabled = true
        }
        if (::tvPitchHz.isInitialized) {
            tvPitchHz.text = "-- Hz"
            tvPitchNote.text = LangManager.tr("Nốt: --")
        }
    }

    // --- TONE GENERATOR / WATER EJECT ---
    private fun startTone(freqHz: Double) {
        stopTone()
        val sampleRate = 44100
        val bufSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 10)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        applyStereoGain()
        track.play()
        isTonePlaying = true

        btnToggleTone.text = LangManager.tr("Dừng phát âm")
        btnToggleTone.setBackgroundColor(ContextCompat.getColor(this, R.color.danger))

        toneThread = Thread {
            val samples = ShortArray(1024)
            var phase = 0.0
            while (isTonePlaying) {
                val freq = currentToneFreq
                val step = 2.0 * PI * freq / sampleRate
                for (i in samples.indices) {
                    samples[i] = (sin(phase) * Short.MAX_VALUE * 0.9).toInt().toShort()
                    phase += step
                    if (phase >= 2.0 * PI) phase -= 2.0 * PI
                }
                track.write(samples, 0, samples.size)
            }
        }.apply { start() }
    }

    private fun stopTone() {
        isTonePlaying = false
        try { toneThread?.join(200) } catch (_: Exception) {}
        toneThread = null
        try { audioTrack?.stop() } catch (_: Exception) {}
        try { audioTrack?.release() } catch (_: Exception) {}
        audioTrack = null

        btnToggleTone.text = LangManager.tr("Phát âm thử loa")
        btnToggleTone.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
    }

    // --- FLASHLIGHT / SOS / MORSE ---
    private fun setTorch(on: Boolean) {
        val id = torchCameraId ?: run {
            Toast.makeText(this, LangManager.tr("Máy không có đèn flash sau"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            cameraManager.setTorchMode(id, on)
            isTorchOn = on
            runOnUiThread {
                btnTorchToggle.text = if (on) LangManager.tr("TẮT ĐÈN PIN") else LangManager.tr("BẬT ĐÈN PIN")
                btnTorchToggle.setBackgroundColor(
                    ContextCompat.getColor(this, if (on) R.color.warn else R.color.btn_secondary)
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun encodeMorse(text: String): String =
        text.mapNotNull { morseMap[it] }.joinToString(" ")

    private fun startMorsePattern(text: String, loop: Boolean) {
        if (!morseUseFlash && !morseUseBeep && !morseUseVibrate) {
            Toast.makeText(this, LangManager.tr("Hãy chọn ít nhất 1 chế độ phát: Đèn, Tiếng hoặc Rung"), Toast.LENGTH_SHORT).show()
            return
        }
        val activeFlash = morseUseFlash && torchCameraId != null
        val activeBeep = morseUseBeep
        val activeVibrate = morseUseVibrate
        if (morseUseFlash && torchCameraId == null) {
            Toast.makeText(this, LangManager.tr("Máy không có đèn flash sau"), Toast.LENGTH_SHORT).show()
            if (!activeBeep && !activeVibrate) return
        }
        stopBlinkLoop()
        val encoded = text.mapNotNull { morseMap[it] }.joinToString(" ")
        tvMorsePreview.text = encoded.ifEmpty { LangManager.tr("Không có ký tự hợp lệ (dùng A-Z, 0-9)") }
        if (encoded.isEmpty()) return

        isBlinking = true
        btnSosToggle.text = LangManager.tr("Dừng chớp")
        btnSendMorse.text = LangManager.tr("Dừng phát")

        // Đồng bộ với tốc độ bộ giải mã Nghe & Dịch (dot: 25–155ms, dash: 155–900ms, cách chữ: >=170ms, cách từ: >=520ms)
        val unitMs = 90L
        blinkThread = Thread {
            try {
                do {
                    for (ch in encoded) {
                        if (!isBlinking) break
                        when (ch) {
                            '.', '-' -> {
                                val dur = if (ch == '.') unitMs else unitMs * 3
                                if (activeFlash) setTorch(true)
                                if (activeVibrate) {
                                    vibrator?.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE))
                                }
                                if (activeBeep) {
                                    playBeepBlocking(760.0, dur)
                                } else {
                                    Thread.sleep(dur)
                                }
                                if (activeFlash) setTorch(false)
                                Thread.sleep(unitMs)
                            }
                            ' ' -> Thread.sleep(unitMs * 2)
                            '/' -> Thread.sleep(unitMs * 6)
                        }
                    }
                    if (loop && isBlinking) Thread.sleep(unitMs * 7)
                } while (loop && isBlinking)
            } catch (_: InterruptedException) {
            } finally {
                isBlinking = false
                if (activeFlash) setTorch(false)
                runOnUiThread {
                    btnSosToggle.text = LangManager.tr("Chớp SOS khẩn cấp")
                    btnSendMorse.text = LangManager.tr("Phát mã Morse")
                }
            }
        }.apply { start() }
    }

    private fun playBeepBlocking(freqHz: Double, durationMs: Long) {
        val sampleRate = 44100
        val numSamples = ((sampleRate * durationMs) / 1000L).toInt().coerceAtLeast(1)
        val pcm = ShortArray(numSamples)
        val fadeSamples = (sampleRate * 0.006).toInt().coerceAtLeast(1)
        for (i in 0 until numSamples) {
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > numSamples - fadeSamples -> (numSamples - i).toDouble() / fadeSamples
                else -> 1.0
            }
            val angle = 2.0 * PI * i * freqHz / sampleRate
            pcm[i] = (sin(angle) * env * 22000.0).toInt().toShort()
        }
        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(numSamples * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, numSamples)
            track.play()
            Thread.sleep(durationMs)
        } catch (_: Exception) {
        } finally {
            try { track?.stop() } catch (_: Exception) {}
            try { track?.release() } catch (_: Exception) {}
        }
    }

    private fun stopBlinkLoop() {
        isBlinking = false
        blinkThread?.interrupt()
        blinkThread = null
        btnSosToggle.text = LangManager.tr("Chớp SOS khẩn cấp")
        btnSendMorse.text = LangManager.tr("Phát mã Morse")
    }


    // --- DEVICE INFO ---
    private fun updateDeviceInfoPanel() {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val tempC = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val chargingText = if (status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        ) LangManager.tr("Đang sạc") else LangManager.tr("Dùng pin")

        val refreshRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.refreshRate ?: 60f
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.refreshRate
        }

        val allSensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
        val hasBaro = if (pressureSensor != null) LangManager.tr("Có") else LangManager.tr("Không")

        tvDeviceSpecs.text = buildString {
            appendLine(LangManager.tr("• Thiết bị: ${Build.MANUFACTURER} ${Build.MODEL}"))
            appendLine(LangManager.tr("• Hệ điều hành: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"))
            appendLine(LangManager.tr("• Màn hình: ${String.format(Locale.getDefault(), "%.0f Hz", refreshRate)}"))
            appendLine(LangManager.tr("• Pin: $pct% ($chargingText) • Nhiệt độ: ${String.format(Locale.getDefault(), "%.1f°C", tempC)}"))
            appendLine(LangManager.tr("• Áp suất kế (Barometer): $hasBaro"))
            append(LangManager.tr("• Tổng số cảm biến: ${allSensors.size}"))
        }

        val keyNames = allSensors.take(16).joinToString("\n") { s -> "• ${s.name}" }
        val extra = if (allSensors.size > 16) LangManager.tr("\n... và ${allSensors.size - 16} cảm biến khác") else ""
        tvSensorList.text = keyNames + extra
    }

    // --- TIMER HELPERS ---
    private fun selectTimerSub(sub: Int) {
        if (sub != 1) cancelF1Sequence()
        subPanelCube.visibility = if (sub == 0) View.VISIBLE else View.GONE
        subPanelF1.visibility = if (sub == 1) View.VISIBLE else View.GONE
        subPanelChess.visibility = if (sub == 2) View.VISIBLE else View.GONE

        val activeBg = ContextCompat.getColor(this, R.color.accent)
        val inactiveBg = ContextCompat.getColor(this, R.color.btn_secondary)
        val activeText = ContextCompat.getColor(this, R.color.text_primary)
        val inactiveText = ContextCompat.getColor(this, R.color.text_secondary)

        listOf(btnSubCube, btnSubF1, btnSubChess).forEachIndexed { i, btn ->
            btn.setBackgroundColor(if (i == sub) activeBg else inactiveBg)
            btn.setTextColor(if (i == sub) activeText else inactiveText)
        }
        buzzClick(light = true)
    }

    private fun recordCubeSolve(ms: Long) {
        cubeSolvesMs.add(ms)
        val best = cubeSolvesMs.minOrNull() ?: ms
        tvCubeBest.text = String.format(Locale.getDefault(), "%.3fs", best / 1000.0)

        if (cubeSolvesMs.size >= 5) {
            val last5 = cubeSolvesMs.takeLast(5).sorted()
            val avgMs = (last5[1] + last5[2] + last5[3]) / 3.0
            tvCubeAo5.text = String.format(Locale.getDefault(), "%.3fs", avgMs / 1000.0)
        }

        val recentList = cubeSolvesMs.takeLast(5).reversed()
        val total = cubeSolvesMs.size
        val lines = recentList.mapIndexed { idx, msVal ->
            val orderNum = total - idx
            String.format(Locale.getDefault(), "#%d   %.3fs", orderNum, msVal / 1000.0)
        }.joinToString("\n")
        tvCubeRecent.text = LangManager.tr("Lịch sử gần đây ($total lần):\n$lines")
    }

    private fun onF1PadTap() {
        when (f1State) {
            0, 3 -> startF1Sequence()
            1 -> {
                cancelF1Sequence()
                f1State = 3
                tvF1Result.text = LangManager.tr("BẤM SỚM!")
                tvF1Result.setTextColor(ContextCompat.getColor(this, R.color.danger))
                tvF1Hint.text = LangManager.tr("Jump Start! Chạm để thử lại")
                buzzClick(light = false)
            }
            2 -> completeF1Reaction()
        }
    }

    private fun completeF1Reaction() {
        val reactionMs = (SystemClock.elapsedRealtimeNanos() - f1GoNs) / 1_000_000L
        f1State = 3
        val actionHint = if (f1TriggerMode == 1) LangManager.tr("Giữ tay để thử lại") else LangManager.tr("Chạm để thử lại")
        tvF1Result.text = "$reactionMs ms"
        tvF1Result.setTextColor(ContextCompat.getColor(this, R.color.accent))
        tvF1Hint.text = when {
            reactionMs < 200 -> LangManager.tr("Phản xạ cấp tay đua! $actionHint")
            reactionMs < 260 -> LangManager.tr("Rất nhanh! $actionHint")
            else -> LangManager.tr("Ổn rồi! $actionHint")
        }
        if (reactionMs < f1BestMs) {
            f1BestMs = reactionMs
            prefs.edit().putLong("f1_best_ms", f1BestMs).apply()
            tvF1Best.text = "$f1BestMs ms"
        }
        buzzClick(light = false)
    }

    private fun updateF1IdleHint() {
        val trig = if (f1TriggerMode == 1) LangManager.tr("Giữ tay trên ô để bắt đầu • Thả tay khi có tín hiệu!") else LangManager.tr("Chạm vào đây để bắt đầu • Chạm nhanh khi có tín hiệu!")
        val src = if (f1SourceMode == 1) LangManager.tr(" (âm thanh riêng)") else LangManager.tr(" (5 đèn + bíp)")
        tvF1Hint.text = trig + src
    }

    private fun startF1Sequence() {
        if (f1SourceMode == 1 && (f1CustomAudioFile == null || !f1CustomAudioFile!!.exists())) {
            Toast.makeText(this, LangManager.tr("Hãy ghi âm hoặc tải file âm thanh trước nhé"), Toast.LENGTH_SHORT).show()
            return
        }
        cancelF1Sequence()
        stopF1MediaPlayer()
        f1State = 1
        setF1Lights(0)

        if (f1SourceMode == 0) {
            tvF1Result.text = LangManager.tr("Chờ đèn...")
            tvF1Result.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            tvF1Hint.text = if (f1TriggerMode == 1) LangManager.tr("Giữ nguyên tay... đợi 5 đèn tắt + tiếng bíp!") else LangManager.tr("Đợi 5 đèn tắt + tiếng bíp rồi mới chạm!")

            for (i in 1..5) {
                val r = Runnable { setF1Lights(i) }
                f1SeqRunnables.add(r)
                timerHandler.postDelayed(r, i * 850L)
            }

            val randomDelay = (1200L..3800L).random()
            val goRunnable = Runnable {
                setF1Lights(0)
                f1State = 2
                f1GoNs = SystemClock.elapsedRealtimeNanos()
                tvF1Result.text = if (f1TriggerMode == 1) LangManager.tr("THẢ!") else LangManager.tr("CHẠM!")
                tvF1Result.setTextColor(ContextCompat.getColor(this, R.color.accent))
                Thread { playBeepBlocking(1050.0, 120L) }.start()
            }
            f1SeqRunnables.add(goRunnable)
            timerHandler.postDelayed(goRunnable, 5 * 850L + randomDelay)
        } else {
            tvF1Result.text = LangManager.tr("Lắng nghe...")
            tvF1Result.setTextColor(ContextCompat.getColor(this, R.color.warn))
            tvF1Hint.text = if (f1TriggerMode == 1) LangManager.tr("Giữ nguyên tay... thả ngay khi nghe tiếng!") else LangManager.tr("Chạm ngay khi nghe âm thanh phát ra!")

            val randomDelay = (1500L..4200L).random()
            val goRunnable = Runnable {
                f1State = 2
                f1GoNs = SystemClock.elapsedRealtimeNanos()
                tvF1Result.text = if (f1TriggerMode == 1) LangManager.tr("THẢ!") else LangManager.tr("CHẠM!")
                tvF1Result.setTextColor(ContextCompat.getColor(this, R.color.accent))
                playF1CustomAudio()
            }
            f1SeqRunnables.add(goRunnable)
            timerHandler.postDelayed(goRunnable, randomDelay)
        }
    }

    private fun ensureMicAndStartF1Record() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startF1Recording()
        } else {
            pendingF1MicRecord = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startF1Recording() {
        stopF1MediaPlayer()
        stopF1Recording()
        val outFile = File(filesDir, "f1_custom_audio.m4a")
        try {
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(96000)
            rec.setAudioSamplingRate(44100)
            rec.setOutputFile(outFile.absolutePath)
            rec.prepare()
            rec.start()
            f1MediaRecorder = rec
            f1CustomAudioFile = outFile
            isF1Recording = true
            btnF1Record.text = LangManager.tr("Dừng ghi")
            btnF1Record.setBackgroundColor(ContextCompat.getColor(this, R.color.danger))
            tvF1AudioStatus.text = LangManager.tr("Đang ghi âm... bấm Dừng ghi khi xong")
        } catch (_: Exception) {
            tvF1AudioStatus.text = LangManager.tr("Không ghi âm được trên máy này")
            isF1Recording = false
        }
    }

    private fun stopF1Recording() {
        if (!isF1Recording && f1MediaRecorder == null) return
        try { f1MediaRecorder?.stop() } catch (_: Exception) {}
        try { f1MediaRecorder?.release() } catch (_: Exception) {}
        f1MediaRecorder = null
        isF1Recording = false
        val f = f1CustomAudioFile
        if (f != null && f.exists() && f.length() > 0L) {
            prefs.edit().putString("f1_custom_audio_path", f.absolutePath).apply()
        }
        if (::btnF1Record.isInitialized) {
            btnF1Record.text = LangManager.tr("Ghi âm")
            btnF1Record.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
            updateF1AudioStatusUi()
        }
    }

    private fun copyPickedF1Audio(uri: Uri) {
        try {
            val outFile = File(filesDir, "f1_custom_audio_file")
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (outFile.exists() && outFile.length() > 0L) {
                f1CustomAudioFile = outFile
                prefs.edit().putString("f1_custom_audio_path", outFile.absolutePath).apply()
                updateF1AudioStatusUi()
                Toast.makeText(this, LangManager.tr("Đã lưu file âm thanh!"), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, LangManager.tr("File âm thanh trống"), Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, LangManager.tr("Không đọc được file âm thanh"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun playF1CustomAudio() {
        val f = f1CustomAudioFile
        if (f == null || !f.exists() || f.length() == 0L) {
            Toast.makeText(this, LangManager.tr("Chưa có âm thanh nào được lưu"), Toast.LENGTH_SHORT).show()
            return
        }
        stopF1MediaPlayer()
        try {
            f1MediaPlayer = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                setOnCompletionListener { stopF1MediaPlayer() }
                prepare()
                start()
            }
        } catch (_: Exception) {
            stopF1MediaPlayer()
            Toast.makeText(this, LangManager.tr("Không phát được file âm thanh"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopF1MediaPlayer() {
        try { f1MediaPlayer?.stop() } catch (_: Exception) {}
        try { f1MediaPlayer?.release() } catch (_: Exception) {}
        f1MediaPlayer = null
    }

    private fun updateF1AudioStatusUi() {
        val f = f1CustomAudioFile
        if (f != null && f.exists() && f.length() > 0L) {
            val kb = (f.length() / 1024L).coerceAtLeast(1L)
            tvF1AudioStatus.text = LangManager.tr("Đã sẵn sàng âm thanh riêng (${kb} KB)")
            tvF1AudioStatus.setTextColor(ContextCompat.getColor(this, R.color.accent))
        } else {
            tvF1AudioStatus.text = LangManager.tr("Chưa có âm thanh riêng — ghi âm hoặc tải file lên")
            tvF1AudioStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        }
    }

    private fun cancelF1Sequence() {
        f1SeqRunnables.forEach { timerHandler.removeCallbacks(it) }
        f1SeqRunnables.clear()
        setF1Lights(0)
        if (f1State == 1 || f1State == 2) f1State = 0
    }

    private fun setF1Lights(litCount: Int) {
        f1Lights.forEachIndexed { i, v ->
            v.setBackgroundResource(if (i < litCount) R.drawable.bg_f1_light_on else R.drawable.bg_f1_light_off)
        }
    }

    private fun buzzClick(light: Boolean) {
        val vib = vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val effectId = if (light) VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_CLICK
            vib.vibrate(VibrationEffect.createPredefined(effectId))
        } else {
            vib.vibrate(VibrationEffect.createOneShot(if (light) 15L else 30L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    // --- PITCH DETECTION (AUTOCORRELATION TUNER) ---
    private fun detectPitchHz(buffer: ShortArray, size: Int, sampleRate: Int): Double {
        val window = minOf(size, 1024)
        if (window < 256) return -1.0
        val minLag = sampleRate / 1200 // max ~1200 Hz
        val maxLag = minOf(sampleRate / 65, window / 2) // min ~65 Hz
        if (minLag >= maxLag) return -1.0

        var zeroLag = 0.0
        for (i in 0 until window - maxLag) {
            val s = buffer[i].toDouble()
            zeroLag += s * s
        }
        if (zeroLag < 1.0) return -1.0

        var bestLag = -1
        var bestCorr = 0.0
        for (lag in minLag..maxLag) {
            var corr = 0.0
            for (i in 0 until window - maxLag) {
                corr += buffer[i].toDouble() * buffer[i + lag].toDouble()
            }
            val norm = corr / zeroLag
            if (norm > bestCorr) {
                bestCorr = norm
                bestLag = lag
            }
        }
        return if (bestLag > 0 && bestCorr > 0.35) sampleRate.toDouble() / bestLag else -1.0
    }

    private fun freqToNoteName(freqHz: Double): String {
        val noteNames = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val midiFloat = 69.0 + 12.0 * (log10(freqHz / 440.0) / log10(2.0))
        val midi = midiFloat.roundToInt()
        val cents = ((midiFloat - midi) * 100.0).roundToInt()
        val name = noteNames[((midi % 12) + 12) % 12]
        val octave = (midi / 12) - 1
        val sign = if (cents >= 0) "+" else ""
        return "$name$octave ($sign${cents}¢)"
    }

    // --- TOOLS V5 SETUP: SPEEDOMETER / COUNTER / RANDOM ---
    private fun setupV5Tools() {
        // Noise WAV recorder
        btnDbAutoCal.setOnClickListener {
            buzzClick(true)
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                startDbAutoCalibration()
            } else {
                pendingDbAutoCal = true
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        btnNoiseRecordWav.setOnClickListener {
            buzzClick(false)
            if (isRecordingNoiseWav) {
                stopNoiseWavRecording(saveToStorage = true)
                stopMicIfIdle()
            } else {
                val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    startNoiseWavRecording()
                    startNoiseMeter()
                } else {
                    pendingStartNoiseWav = true
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        // Background GPS toggle
        cbSpeedBackground.setOnCheckedChangeListener { _, checked ->
            speedBackgroundEnabled = checked
            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (isTrackingSpeed) {
                if (checked) {
                    SpeedTrackingService.startOrUpdate(this, buildSpeedNotifText())
                } else {
                    SpeedTrackingService.stop(this)
                }
            }
        }

        // Speedometer
        btnSpeedKmh.setOnClickListener { buzzClick(true); setSpeedUnit(0) }
        btnSpeedMs.setOnClickListener { buzzClick(true); setSpeedUnit(1) }
        btnSpeedMph.setOnClickListener { buzzClick(true); setSpeedUnit(2) }
        btnSpeedToggle.setOnClickListener {
            buzzClick(false)
            if (isTrackingSpeed) stopSpeedTracking() else ensureLocationPermissionAndStart()
        }
        btnSpeedReset.setOnClickListener {
            buzzClick(true)
            lastSpeedMs = 0.0
            maxSpeedMs = 0.0
            speedSumMs = 0.0
            speedSamples = 0
            totalDistM = 0.0
            lastGpsLocation = null
            renderSpeedStats()
            tvSpeedAcc.text = LangManager.tr("Sai số GPS: -- m")
            tvSpeedCoords.text = LangManager.tr("Tọa độ: --")
        }

        // Counter
        renderCounter()
        btnStep1.setOnClickListener { buzzClick(true); setCounterStep(1) }
        btnStep5.setOnClickListener { buzzClick(true); setCounterStep(5) }
        btnStep10.setOnClickListener { buzzClick(true); setCounterStep(10) }
        btnCounterPlus.setOnClickListener {
            buzzClick(true)
            counterValue += counterStep
            saveAndRenderCounter()
        }
        btnCounterMinus.setOnClickListener {
            buzzClick(true)
            counterValue -= counterStep
            saveAndRenderCounter()
        }
        btnCounterReset.setOnClickListener {
            buzzClick(false)
            counterValue = 0
            saveAndRenderCounter()
        }

        // Random
        btnSubCoin.setOnClickListener { buzzClick(true); selectRandomSub(0) }
        btnSubDice.setOnClickListener { buzzClick(true); selectRandomSub(1) }
        btnSubNumber.setOnClickListener { buzzClick(true); selectRandomSub(2) }

        btnFlipCoin.setOnClickListener {
            buzzClick(false)
            val isHeads = Random.nextBoolean()
            if (isHeads) {
                coinHeads++
                tvCoinResult.text = LangManager.tr("NGỬA")
                tvCoinResult.setTextColor(ContextCompat.getColor(this, R.color.accent))
            } else {
                coinTails++
                tvCoinResult.text = LangManager.tr("SẤP")
                tvCoinResult.setTextColor(ContextCompat.getColor(this, R.color.warn))
            }
            tvCoinStats.text = LangManager.tr("Sấp: $coinTails  •  Ngửa: $coinHeads")
        }
        btnResetCoin.setOnClickListener {
            buzzClick(true)
            coinHeads = 0
            coinTails = 0
            tvCoinResult.text = LangManager.tr("TUNG?")
            tvCoinResult.setTextColor(ContextCompat.getColor(this, R.color.warn))
            tvCoinStats.text = LangManager.tr("Sấp: 0  •  Ngửa: 0")
        }

        diceCountBtns.forEachIndexed { idx, btn ->
            btn.setOnClickListener {
                buzzClick(true)
                diceCount = idx + 1
                updateDiceCountButtons()
            }
        }
        updateDiceCountButtons()
        btnRollDice.setOnClickListener {
            buzzClick(false)
            val faces = arrayOf("⚀", "⚁", "⚂", "⚃", "⚄", "⚅")
            val rolls = List(diceCount) { Random.nextInt(1, 7) }
            tvDiceFaces.text = rolls.joinToString(" ") { faces[it - 1] }
            tvDiceDetail.text = LangManager.tr("Chi tiết: ${rolls.joinToString(" + ")}")
            tvDiceTotal.text = LangManager.tr("Tổng: ${rolls.sum()}")
        }

        btnPickNumber.setOnClickListener {
            buzzClick(false)
            val minV = etRandMin.text.toString().toIntOrNull()
            val maxV = etRandMax.text.toString().toIntOrNull()
            if (minV == null || maxV == null || minV > maxV) {
                Toast.makeText(this, LangManager.tr("Khoảng số chưa hợp lệ"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val rangeSize = (maxV.toLong() - minV.toLong() + 1L)
            if (rangeSize > 1000000L && cbNoRepeat.isChecked) {
                Toast.makeText(this, LangManager.tr("Khoảng quá lớn cho chế độ không lặp"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val picked = if (cbNoRepeat.isChecked) {
                val available = (minV..maxV).filter { it !in usedRandNumbers }
                if (available.isEmpty()) {
                    Toast.makeText(this, LangManager.tr("Đã quay hết tất cả số trong khoảng!"), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val num = available[Random.nextInt(available.size)]
                usedRandNumbers.add(num)
                num
            } else {
                Random.nextInt(minV, maxV + 1)
            }
            tvRandNumber.text = picked.toString()
            randHistory.add(0, picked)
            if (randHistory.size > 15) randHistory.removeAt(randHistory.lastIndex)
            run {
                val prefix = if (LangManager.isEnglish) "History: " else "Lịch sử: "
                val sb = SpannableStringBuilder(prefix)
                randHistory.forEachIndexed { idx, num ->
                    if (idx > 0) sb.append(", ")
                    val start = sb.length
                    sb.append(num.toString())
                    if (idx == 0) {
                        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        sb.setSpan(ForegroundColorSpan(ContextCompat.getColor(this, R.color.text_primary)), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                tvRandHistory.text = sb
            }
        }
        btnResetNumber.setOnClickListener {
            buzzClick(true)
            usedRandNumbers.clear()
            randHistory.clear()
            tvRandNumber.text = "--"
            tvRandHistory.text = LangManager.tr("Lịch sử: --")
        }
    }

    // --- SPEEDOMETER HELPERS ---
    private fun setSpeedUnit(unit: Int) {
        speedUnit = unit
        val active = ContextCompat.getColor(this, R.color.accent)
        val inactive = ContextCompat.getColor(this, R.color.btn_secondary)
        btnSpeedKmh.setBackgroundColor(if (unit == 0) active else inactive)
        btnSpeedMs.setBackgroundColor(if (unit == 1) active else inactive)
        btnSpeedMph.setBackgroundColor(if (unit == 2) active else inactive)
        tvSpeedUnit.text = when (unit) {
            1 -> "m/s"
            2 -> "mph"
            else -> "km/h"
        }
        renderSpeedStats()
    }

    private fun formatSpeed(ms: Double): String {
        val valConv = when (speedUnit) {
            1 -> ms
            2 -> ms * 2.236936
            else -> ms * 3.6
        }
        return String.format(Locale.getDefault(), "%.1f", valConv)
    }

    private fun renderSpeedStats() {
        tvSpeedValue.text = formatSpeed(lastSpeedMs)
        tvSpeedMax.text = formatSpeed(maxSpeedMs)
        val avgMs = if (speedSamples > 0) speedSumMs / speedSamples else 0.0
        tvSpeedAvg.text = formatSpeed(avgMs)
        tvSpeedDist.text = String.format(Locale.getDefault(), "%.2f km", totalDistM / 1000.0)
    }

    private fun ensureLocationPermissionAndStart() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            startSpeedTracking()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startSpeedTracking() {
        if (isTrackingSpeed) return
        val gpsEnabled = try { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (_: Exception) { false }
        if (!gpsEnabled) {
            tvSpeedStatus.text = LangManager.tr("Hãy bật Vị trí (GPS) trên thanh trạng thái máy")
            return
        }
        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, gpsListener, Looper.getMainLooper())
            isTrackingSpeed = true
            btnSpeedToggle.text = LangManager.tr("Dừng GPS")
            btnSpeedToggle.setBackgroundColor(ContextCompat.getColor(this, R.color.danger))
            tvSpeedStatus.text = LangManager.tr("Đang dò vệ tinh GPS... (ra ngoài trời sẽ nhanh hơn)")
            if (speedBackgroundEnabled) {
                SpeedTrackingService.startOrUpdate(this, buildSpeedNotifText())
            }
        } catch (e: Exception) {
            tvSpeedStatus.text = LangManager.tr("Không khởi tạo được GPS")
        }
    }

    private fun stopSpeedTracking() {
        if (!isTrackingSpeed) return
        try { locationManager.removeUpdates(gpsListener) } catch (_: Exception) {}
        isTrackingSpeed = false
        SpeedTrackingService.stop(this)
        if (::btnSpeedToggle.isInitialized) {
            btnSpeedToggle.text = LangManager.tr("Bắt đầu GPS")
            btnSpeedToggle.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            tvSpeedStatus.text = LangManager.tr("Đã tạm dừng đo GPS")
        }
    }

    private fun handleGpsUpdate(location: Location) {
        val acc = if (location.hasAccuracy()) location.accuracy else 999f
        tvSpeedAcc.text = LangManager.tr(String.format(Locale.getDefault(), "Sai số GPS: ±%.0f m", acc))
        tvSpeedCoords.text = String.format(Locale.getDefault(), "%.5f, %.5f", location.latitude, location.longitude)

        if (acc > 25f) {
            tvSpeedStatus.text = LangManager.tr("Tín hiệu yếu (±${acc.toInt()} m) — hãy ra nơi thoáng hơn")
            return
        }
        tvSpeedStatus.text = LangManager.tr("Tín hiệu GPS tốt (±${acc.toInt()} m)")

        val rawMs = if (location.hasSpeed()) location.speed.toDouble() else 0.0
        val filteredMs = if (rawMs < 0.5) 0.0 else rawMs
        lastSpeedMs = filteredMs
        if (filteredMs > maxSpeedMs) maxSpeedMs = filteredMs
        if (filteredMs >= 0.5) {
            speedSumMs += filteredMs
            speedSamples++
        }

        val prev = lastGpsLocation
        if (prev != null) {
            val delta = prev.distanceTo(location)
            if (delta >= 1.5f && delta < 500f) {
                totalDistM += delta.toDouble()
            }
        }
        lastGpsLocation = location
        renderSpeedStats()
        if (speedBackgroundEnabled && isTrackingSpeed) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastNotifUpdateMs >= 1000L) {
                lastNotifUpdateMs = now
                SpeedTrackingService.updateText(this, buildSpeedNotifText())
            }
        }
    }

    private fun buildSpeedNotifText(): String {
        val spd = formatSpeed(lastSpeedMs)
        val unit = tvSpeedUnit.text.toString()
        val dist = String.format(Locale.getDefault(), "%.2f km", totalDistM / 1000.0)
        return LangManager.tr("$spd $unit  •  Quãng đường: $dist")
    }

    // --- NOISE WAV RECORDER HELPERS ---
    private fun startNoiseWavRecording() {
        try {
            val tmp = File(cacheDir, "noise_rec_tmp.wav")
            if (tmp.exists()) tmp.delete()
            val fos = FileOutputStream(tmp)
            fos.write(ByteArray(44)) // placeholder WAV header
            wavTempFile = tmp
            wavOutStream = fos
            wavBytesWritten = 0L
            isRecordingNoiseWav = true
            btnNoiseRecordWav.text = LangManager.tr("Dừng & Lưu file (.WAV)")
            btnNoiseRecordWav.setBackgroundColor(ContextCompat.getColor(this, R.color.danger))
            tvNoiseRecStatus.text = LangManager.tr("Đang ghi âm song song cùng đo dB...")
            tvNoiseRecStatus.setTextColor(ContextCompat.getColor(this, R.color.danger))
        } catch (_: Exception) {
            isRecordingNoiseWav = false
            tvNoiseRecStatus.text = LangManager.tr("Không tạo được file ghi âm")
        }
    }

    private fun writePcmToWav(buffer: ShortArray, read: Int) {
        val fos = wavOutStream ?: return
        try {
            val byteBuf = ByteArray(read * 2)
            for (i in 0 until read) {
                val s = buffer[i].toInt()
                byteBuf[i * 2] = (s and 0xFF).toByte()
                byteBuf[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
            }
            fos.write(byteBuf)
            wavBytesWritten += byteBuf.size
        } catch (_: Exception) {
        }
    }

    private fun stopNoiseWavRecording(saveToStorage: Boolean) {
        isRecordingNoiseWav = false
        val fos = wavOutStream
        wavOutStream = null
        try { fos?.flush() } catch (_: Exception) {}
        try { fos?.close() } catch (_: Exception) {}

        val tmp = wavTempFile
        val dataBytes = wavBytesWritten
        wavTempFile = null
        wavBytesWritten = 0L

        if (::btnNoiseRecordWav.isInitialized) {
            btnNoiseRecordWav.text = LangManager.tr("Bắt đầu ghi âm (.WAV)")
            btnNoiseRecordWav.setBackgroundColor(ContextCompat.getColor(this, R.color.btn_secondary))
        }

        if (!saveToStorage || tmp == null || !tmp.exists() || dataBytes <= 0L) {
            if (::tvNoiseRecStatus.isInitialized) {
                tvNoiseRecStatus.text = LangManager.tr("Chưa có dữ liệu ghi âm")
                tvNoiseRecStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            }
            return
        }

        try {
            writeWavHeader(tmp, dataBytes, 44100, 1, 16)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "Tools_dB_$stamp.wav"
            val savedMsg = saveWavToMusicTools(tmp, fileName)
            tmp.delete()
            if (::tvNoiseRecStatus.isInitialized) {
                tvNoiseRecStatus.text = savedMsg
                tvNoiseRecStatus.setTextColor(ContextCompat.getColor(this, R.color.accent))
            }
            Toast.makeText(this, savedMsg, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            if (::tvNoiseRecStatus.isInitialized) {
                tvNoiseRecStatus.text = LangManager.tr("Lưu file thất bại")
                tvNoiseRecStatus.setTextColor(ContextCompat.getColor(this, R.color.danger))
            }
        }
    }

    private fun writeWavHeader(file: File, totalAudioLen: Long, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val totalDataLen = totalAudioLen + 36L
        val byteRate = sampleRate.toLong() * channels * bitsPerSample / 8L
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * bitsPerSample / 8).toByte(); header[33] = 0
        header[34] = bitsPerSample.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xff).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xff).toByte()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    private fun saveWavToMusicTools(src: File, fileName: String): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Tools")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore insert failed")
            contentResolver.openOutputStream(uri)?.use { out ->
                src.inputStream().use { inp -> inp.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            LangManager.tr("Đã lưu: Music/Tools/$fileName")
        } else {
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Tools")
            if (!dir.exists()) dir.mkdirs()
            val dst = File(dir, fileName)
            src.copyTo(dst, overwrite = true)
            LangManager.tr("Đã lưu: ${dst.absolutePath}")
        }
    }

    // --- COUNTER HELPERS ---
    private fun setCounterStep(step: Int) {
        counterStep = step
        prefs.edit().putInt("counter_step", step).apply()
        renderCounter()
    }

    private fun saveAndRenderCounter() {
        prefs.edit().putInt("counter_val", counterValue).apply()
        renderCounter()
    }

    private fun renderCounter() {
        tvCounterValue.text = counterValue.toString()
        btnCounterPlus.text = "+$counterStep"
        btnCounterMinus.text = "-$counterStep"
        val active = ContextCompat.getColor(this, R.color.accent)
        val inactive = ContextCompat.getColor(this, R.color.btn_secondary)
        btnStep1.setBackgroundColor(if (counterStep == 1) active else inactive)
        btnStep5.setBackgroundColor(if (counterStep == 5) active else inactive)
        btnStep10.setBackgroundColor(if (counterStep == 10) active else inactive)
    }

    // --- RANDOM HELPERS ---
    private fun selectRandomSub(idx: Int) {
        subPanelCoin.visibility = if (idx == 0) View.VISIBLE else View.GONE
        subPanelDice.visibility = if (idx == 1) View.VISIBLE else View.GONE
        subPanelNumber.visibility = if (idx == 2) View.VISIBLE else View.GONE
        val active = ContextCompat.getColor(this, R.color.accent)
        val inactive = ContextCompat.getColor(this, R.color.btn_secondary)
        btnSubCoin.setBackgroundColor(if (idx == 0) active else inactive)
        btnSubDice.setBackgroundColor(if (idx == 1) active else inactive)
        btnSubNumber.setBackgroundColor(if (idx == 2) active else inactive)
    }

    private fun updateDiceCountButtons() {
        val active = ContextCompat.getColor(this, R.color.accent)
        val inactive = ContextCompat.getColor(this, R.color.btn_secondary)
        diceCountBtns.forEachIndexed { i, btn ->
            btn.setBackgroundColor(if (i + 1 == diceCount) active else inactive)
        }
    }


    // --- MORSE AUDIO DECODER (MIC) ---
    @SuppressLint("MissingPermission")
    private fun startMorseListener() {
        if (isMorseListening) return
        stopNoiseMeter()
        stopBlinkLoop()
        val reverseMap = morseMap.entries.associate { (k, v) -> v to k }
        val sampleRate = 44100
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf
            )
        } catch (_: Exception) {
            null
        }
        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            try { recorder?.release() } catch (_: Exception) {}
            tvMorseListenStatus.text = LangManager.tr("Không khởi tạo được Micro")
            return
        }

        isMorseListening = true
        btnMorseListen.text = LangManager.tr("Dừng nghe")
        btnMorseListen.setBackgroundColor(ContextCompat.getColor(this, R.color.danger))
        tvMorseListenStatus.text = LangManager.tr("Đang nghe tiếng bíp Morse...")

        recorder.startRecording()
        val chunk = ShortArray(512) // ~11.6ms per frame for fast Morse

        morseListenThread = Thread {
            var noiseFloor = 300.0
            var isToneOn = false
            var stateStartMs = SystemClock.elapsedRealtime()
            var letterCommitted = true
            var wordSpaceAdded = true

            try {
                while (isMorseListening) {
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read <= 0) continue
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = chunk[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read)
                    val now = SystemClock.elapsedRealtime()
                    val threshold = maxOf(800.0, noiseFloor * 2.8)
                    val detectedOn = rms > threshold

                    if (!isToneOn && !detectedOn) {
                        noiseFloor = noiseFloor * 0.92 + rms * 0.08
                    }

                    if (detectedOn && !isToneOn) {
                        isToneOn = true
                        stateStartMs = now
                    } else if (!detectedOn && isToneOn) {
                        val dur = now - stateStartMs
                        isToneOn = false
                        stateStartMs = now
                        if (dur in 25L..900L) {
                            val symbol = if (dur < 155L) '.' else '-'
                            morseCurrentLetter.append(symbol)
                            morseDecodedRaw.append(symbol)
                            letterCommitted = false
                            wordSpaceAdded = false
                            val rawStr = morseDecodedRaw.toString()
                            runOnUiThread {
                                if (isMorseListening) tvMorseDecodedRaw.text = LangManager.tr("Tín hiệu: $rawStr")
                            }
                        }
                    } else if (!detectedOn && !isToneOn) {
                        val silenceDur = now - stateStartMs
                        if (!letterCommitted && silenceDur >= 170L) {
                            val code = morseCurrentLetter.toString()
                            morseCurrentLetter.clear()
                            val decodedChar = reverseMap[code] ?: '?'
                            morseDecodedRaw.append(' ')
                            morseDecodedText.append(decodedChar)
                            letterCommitted = true
                            val rawStr = morseDecodedRaw.toString()
                            val txtStr = morseDecodedText.toString()
                            runOnUiThread {
                                if (isMorseListening) {
                                    tvMorseDecodedRaw.text = LangManager.tr("Tín hiệu: $rawStr")
                                    tvMorseDecodedText.text = LangManager.tr("Dịch: $txtStr")
                                }
                            }
                        } else if (letterCommitted && !wordSpaceAdded && silenceDur >= 520L && morseDecodedText.isNotEmpty()) {
                            morseDecodedRaw.append("/ ")
                            morseDecodedText.append(' ')
                            wordSpaceAdded = true
                            val txtStr = morseDecodedText.toString()
                            runOnUiThread {
                                if (isMorseListening) tvMorseDecodedText.text = LangManager.tr("Dịch: $txtStr")
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { recorder.stop() } catch (_: Exception) {}
                try { recorder.release() } catch (_: Exception) {}
                isMorseListening = false
                runOnUiThread {
                    if (::btnMorseListen.isInitialized) {
                        btnMorseListen.text = LangManager.tr("Nghe & Dịch")
                        btnMorseListen.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
                        tvMorseListenStatus.text = LangManager.tr("Đã dừng nghe")
                    }
                }
            }
        }.apply { start() }
    }

    private fun stopMorseListener() {
        isMorseListening = false
        try { morseListenThread?.join(250) } catch (_: Exception) {}
        morseListenThread = null
        if (::btnMorseListen.isInitialized) {
            btnMorseListen.text = LangManager.tr("Nghe & Dịch")
            btnMorseListen.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
        }
    }


    // =========================================================================
    // TAB 17: MÁY ĐẾM NHỊP (METRONOME BPM)
    // =========================================================================
    private fun setupMetronomeAndColorPicker() {
        refreshMetroBeatDots(-1)
        updateMetroBpmDisplay()

        fun setBpm(newBpm: Int) {
            metroBpm = newBpm.coerceIn(40, 240)
            seekMetroBpm.progress = metroBpm - 40
            etMetroBpm.setText(metroBpm.toString())
            updateMetroBpmDisplay()
        }

        findViewById<MaterialButton>(R.id.btnMetroApplyBpm).setOnClickListener {
            buzzClick(true)
            val entered = etMetroBpm.text.toString().trim().toIntOrNull()
            if (entered == null || entered !in 40..240) {
                Toast.makeText(this, LangManager.tr("Nhập BPM từ 40 đến 240"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            setBpm(entered)
        }

        findViewById<MaterialButton>(R.id.btnMetroMinus5).setOnClickListener { buzzClick(true); setBpm(metroBpm - 5) }
        findViewById<MaterialButton>(R.id.btnMetroMinus1).setOnClickListener { buzzClick(true); setBpm(metroBpm - 1) }
        findViewById<MaterialButton>(R.id.btnMetroPlus1).setOnClickListener { buzzClick(true); setBpm(metroBpm + 1) }
        findViewById<MaterialButton>(R.id.btnMetroPlus5).setOnClickListener { buzzClick(true); setBpm(metroBpm + 5) }

        seekMetroBpm.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    metroBpm = (progress + 40).coerceIn(40, 240)
                    updateMetroBpmDisplay()
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        val sigButtons = listOf(
            R.id.btnMetroSig2 to 2,
            R.id.btnMetroSig3 to 3,
            R.id.btnMetroSig4 to 4,
            R.id.btnMetroSig6 to 6
        )
        fun refreshSigButtons() {
            val activeBg = ContextCompat.getColor(this, R.color.accent)
            val inactiveBg = ContextCompat.getColor(this, R.color.btn_secondary)
            val activeTx = ContextCompat.getColor(this, R.color.text_primary)
            val inactiveTx = ContextCompat.getColor(this, R.color.text_secondary)
            sigButtons.forEach { (id, sig) ->
                val b = findViewById<MaterialButton>(id)
                b.setBackgroundColor(if (metroBeatsPerBar == sig) activeBg else inactiveBg)
                b.setTextColor(if (metroBeatsPerBar == sig) activeTx else inactiveTx)
            }
        }
        sigButtons.forEach { (id, sig) ->
            findViewById<MaterialButton>(id).setOnClickListener {
                buzzClick(true)
                metroBeatsPerBar = sig
                refreshSigButtons()
                refreshMetroBeatDots(-1)
            }
        }
        refreshSigButtons()

        fun refreshMetroOutputButtons() {
            val activeBg = ContextCompat.getColor(this, R.color.accent)
            val inactiveBg = ContextCompat.getColor(this, R.color.btn_secondary)
            val activeTx = ContextCompat.getColor(this, R.color.text_primary)
            val inactiveTx = ContextCompat.getColor(this, R.color.text_secondary)
            btnMetroSound.setBackgroundColor(if (metroUseSound) activeBg else inactiveBg)
            btnMetroSound.setTextColor(if (metroUseSound) activeTx else inactiveTx)
            btnMetroVibrate.setBackgroundColor(if (metroUseVibrate) activeBg else inactiveBg)
            btnMetroVibrate.setTextColor(if (metroUseVibrate) activeTx else inactiveTx)
        }
        refreshMetroOutputButtons()
        btnMetroSound.setOnClickListener {
            buzzClick(true)
            metroUseSound = !metroUseSound
            refreshMetroOutputButtons()
        }
        btnMetroVibrate.setOnClickListener {
            buzzClick(true)
            metroUseVibrate = !metroUseVibrate
            refreshMetroOutputButtons()
        }

        btnMetroToggle.setOnClickListener {
            buzzClick(false)
            if (isMetroRunning) stopMetronome() else startMetronome()
        }

        findViewById<MaterialButton>(R.id.btnMetroTap).setOnClickListener {
            buzzClick(true)
            val now = SystemClock.elapsedRealtime()
            while (metroTapTimes.isNotEmpty() && now - metroTapTimes.first() > 2500L) {
                metroTapTimes.removeFirst()
            }
            metroTapTimes.addLast(now)
            if (metroTapTimes.size > 5) metroTapTimes.removeFirst()
            if (metroTapTimes.size >= 2) {
                val avgIntervalMs = (metroTapTimes.last() - metroTapTimes.first()).toDouble() / (metroTapTimes.size - 1)
                if (avgIntervalMs > 100.0) {
                    setBpm((60000.0 / avgIntervalMs).toInt())
                }
            }
        }

        // Color Picker & Harmony init
        applyPickedColor(currentPickedColor)

        btnColorCameraToggle.setOnClickListener {
            buzzClick(true)
            if (isColorCameraOpen) {
                closeColorCamera()
            } else {
                val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) openColorCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }

        btnColorHold.setOnClickListener {
            buzzClick(true)
            isColorHeld = !isColorHeld
            btnColorHold.text = if (isColorHeld) LangManager.tr("Đo tiếp") else LangManager.tr("Giữ màu")
            btnColorHold.setBackgroundColor(
                ContextCompat.getColor(this, if (isColorHeld) R.color.warn else R.color.btn_secondary)
            )
        }

        findViewById<MaterialButton>(R.id.btnColorApplyHex).setOnClickListener {
            buzzClick(true)
            val raw = etColorHexInput.text.toString().trim().removePrefix("#")
            if (raw.length != 6 || !raw.all { it in "0123456789abcdefABCDEF" }) {
                Toast.makeText(this, LangManager.tr("Nhập mã HEX 6 ký tự (VD: #10B981)"), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            isColorHeld = true
            btnColorHold.text = LangManager.tr("Đo tiếp")
            btnColorHold.setBackgroundColor(ContextCompat.getColor(this, R.color.warn))
            applyPickedColor(Color.parseColor("#$raw"))
        }

        findViewById<MaterialButton>(R.id.btnColorCopyHex).setOnClickListener {
            copyColorHexToClipboard(currentPickedColor)
        }
    }

    private fun updateMetroBpmDisplay() {
        tvMetroBpm.text = metroBpm.toString()
        tvMetroTempoName.text = when {
            metroBpm < 60 -> LangManager.tr("Largo (Rất chậm)")
            metroBpm < 76 -> LangManager.tr("Adagio (Chậm)")
            metroBpm < 108 -> LangManager.tr("Andante (Vừa chậm)")
            metroBpm < 120 -> LangManager.tr("Moderato (Vừa)")
            metroBpm < 156 -> LangManager.tr("Allegro (Nhanh)")
            metroBpm < 176 -> LangManager.tr("Vivace (Rất nhanh)")
            else -> LangManager.tr("Presto (Cực nhanh)")
        }
    }

    private fun refreshMetroBeatDots(activeIndex: Int) {
        layoutMetroBeats.removeAllViews()
        val sizePx = (18 * resources.displayMetrics.density).toInt()
        val marginPx = (8 * resources.displayMetrics.density).toInt()
        for (i in 0 until metroBeatsPerBar) {
            val dot = View(this).apply {
                val lp = LinearLayout.LayoutParams(sizePx, sizePx)
                lp.setMargins(marginPx, 0, marginPx, 0)
                layoutParams = lp
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    val fillColor = when {
                        i == activeIndex && i == 0 -> ContextCompat.getColor(this@MainActivity, R.color.danger)
                        i == activeIndex -> ContextCompat.getColor(this@MainActivity, R.color.accent)
                        else -> ContextCompat.getColor(this@MainActivity, R.color.btn_secondary)
                    }
                    setColor(fillColor)
                }
            }
            layoutMetroBeats.addView(dot)
        }
    }

    private fun startMetronome() {
        if (!metroUseSound && !metroUseVibrate) {
            Toast.makeText(this, LangManager.tr("Hãy bật Tiếng hoặc Rung trước khi bắt đầu"), Toast.LENGTH_SHORT).show()
            return
        }
        stopMetronome()
        isMetroRunning = true
        btnMetroToggle.text = LangManager.tr("Dừng")
        btnMetroToggle.setBackgroundColor(ContextCompat.getColor(this, R.color.danger))

        metroThread = Thread {
            var beatIdx = 0
            var nextBeatNs = SystemClock.elapsedRealtimeNanos()
            try {
                while (isMetroRunning) {
                    val currentBeat = beatIdx % metroBeatsPerBar
                    val isAccent = (currentBeat == 0)
                    runOnUiThread {
                        if (isMetroRunning) refreshMetroBeatDots(currentBeat)
                    }
                    if (metroUseVibrate) {
                        val vibMs = if (isAccent) 42L else 24L
                        vibrator?.vibrate(VibrationEffect.createOneShot(vibMs, VibrationEffect.DEFAULT_AMPLITUDE))
                    }
                    if (metroUseSound) {
                        playBeepBlocking(if (isAccent) 1180.0 else 780.0, 32L)
                    }
                    beatIdx++
                    val intervalNs = (60_000_000_000.0 / metroBpm.coerceIn(40, 240)).toLong()
                    nextBeatNs += intervalNs
                    val sleepMs = (nextBeatNs - SystemClock.elapsedRealtimeNanos()) / 1_000_000L
                    if (sleepMs > 0L) Thread.sleep(sleepMs)
                    else nextBeatNs = SystemClock.elapsedRealtimeNanos()
                }
            } catch (_: InterruptedException) {
            } finally {
                isMetroRunning = false
                runOnUiThread {
                    if (::btnMetroToggle.isInitialized) {
                        btnMetroToggle.text = LangManager.tr("Bắt đầu")
                        btnMetroToggle.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
                        refreshMetroBeatDots(-1)
                    }
                }
            }
        }.apply { start() }
    }

    private fun stopMetronome() {
        isMetroRunning = false
        metroThread?.interrupt()
        metroThread = null
        if (::btnMetroToggle.isInitialized) {
            btnMetroToggle.text = LangManager.tr("Bắt đầu")
            btnMetroToggle.setBackgroundColor(ContextCompat.getColor(this, R.color.accent))
            refreshMetroBeatDots(-1)
        }
    }

    // =========================================================================
    // TAB 18: ĐO MÀU & PHỐI MÀU (CAMERA2 + HSL HARMONY)
    // =========================================================================
    @SuppressLint("MissingPermission")
    private fun openColorCamera() {
        if (isColorCameraOpen) return
        if (!colorCameraTexture.isAvailable) {
            colorCameraTexture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    if (currentTab == 18 && !isColorCameraOpen) openColorCamera()
                }
                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    closeColorCamera()
                    return true
                }
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
            return
        }
        val camId = try {
            cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cameraManager.cameraIdList.firstOrNull()
        } catch (_: Exception) {
            null
        }
        if (camId == null) {
            Toast.makeText(this, LangManager.tr("Máy không có camera khả dụng"), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            cameraManager.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    colorCameraDevice = camera
                    val st = colorCameraTexture.surfaceTexture ?: run {
                        camera.close()
                        colorCameraDevice = null
                        return
                    }
                    st.setDefaultBufferSize(640, 480)
                    val surface = Surface(st)
                    val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(surface)
                        set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                    }
                    @Suppress("DEPRECATION")
                    camera.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            colorCaptureSession = session
                            try {
                                session.setRepeatingRequest(req.build(), null, timerHandler)
                                isColorCameraOpen = true
                                runOnUiThread {
                                    btnColorCameraToggle.text = LangManager.tr("Tắt Camera")
                                    btnColorCameraToggle.setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.danger))
                                }
                                timerHandler.postDelayed(colorSampleRunnable, 200L)
                            } catch (_: Exception) {
                                closeColorCamera()
                            }
                        }
                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            closeColorCamera()
                        }
                    }, timerHandler)
                }
                override fun onDisconnected(camera: CameraDevice) = closeColorCamera()
                override fun onError(camera: CameraDevice, error: Int) = closeColorCamera()
            }, timerHandler)
        } catch (_: Exception) {
            Toast.makeText(this, LangManager.tr("Không mở được camera"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun closeColorCamera() {
        timerHandler.removeCallbacks(colorSampleRunnable)
        isColorCameraOpen = false
        try { colorCaptureSession?.close() } catch (_: Exception) {}
        colorCaptureSession = null
        try { colorCameraDevice?.close() } catch (_: Exception) {}
        colorCameraDevice = null
        if (::btnColorCameraToggle.isInitialized) {
            btnColorCameraToggle.text = LangManager.tr("Bật Camera")
            btnColorCameraToggle.setBackgroundColor(ContextCompat.getColor(this, R.color.accent_cyan))
        }
    }

    private fun sampleCenterColorFromTexture() {
        val bmp = colorCameraTexture.bitmap ?: return
        val cx = bmp.width / 2
        val cy = bmp.height / 2
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        for (dx in -3..3) {
            for (dy in -3..3) {
                val px = (cx + dx).coerceIn(0, bmp.width - 1)
                val py = (cy + dy).coerceIn(0, bmp.height - 1)
                val c = bmp.getPixel(px, py)
                rSum += Color.red(c)
                gSum += Color.green(c)
                bSum += Color.blue(c)
                count++
            }
        }
        if (count > 0) {
            val avgColor = Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
            applyPickedColor(avgColor)
        }
        bmp.recycle()
    }

    private fun copyColorHexToClipboard(colorInt: Int) {
        val hex = String.format(Locale.US, "#%06X", 0xFFFFFF and colorInt)
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Color HEX", hex))
        buzzClick(true)
        Toast.makeText(this, LangManager.tr("Đã sao chép $hex"), Toast.LENGTH_SHORT).show()
    }

    private fun applyPickedColor(colorInt: Int) {
        currentPickedColor = colorInt
        val hex = String.format(Locale.US, "#%06X", 0xFFFFFF and colorInt)
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        val hsl = FloatArray(3)
        rgbToHsl(r, g, b, hsl)

        viewColorSwatchMain.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12f * resources.displayMetrics.density
            setColor(colorInt)
            setStroke((1f * resources.displayMetrics.density).toInt(), ContextCompat.getColor(this@MainActivity, R.color.card_stroke))
        }
        tvColorHex.text = hex
        tvColorRgbHsl.text = String.format(
            Locale.getDefault(),
            "RGB: %d, %d, %d  •  HSL: %d°, %d%%, %d%%",
            r, g, b, hsl[0].toInt(), (hsl[1] * 100).toInt(), (hsl[2] * 100).toInt()
        )
        renderColorHarmonies(hsl[0], hsl[1], hsl[2])
    }

    private fun rgbToHsl(r: Int, g: Int, b: Int, out: FloatArray) {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val max = maxOf(rf, gf, bf)
        val min = minOf(rf, gf, bf)
        val l = (max + min) / 2f
        val d = max - min
        val h: Float
        val s: Float
        if (d == 0f) {
            h = 0f
            s = 0f
        } else {
            s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
            h = when (max) {
                rf -> ((gf - bf) / d + (if (gf < bf) 6f else 0f)) * 60f
                gf -> ((bf - rf) / d + 2f) * 60f
                else -> ((rf - gf) / d + 4f) * 60f
            }
        }
        out[0] = (h + 360f) % 360f
        out[1] = s.coerceIn(0f, 1f)
        out[2] = l.coerceIn(0f, 1f)
    }

    private fun hslToRgbInt(hDeg: Float, sIn: Float, lIn: Float): Int {
        val h = ((hDeg % 360f) + 360f) % 360f
        val s = sIn.coerceIn(0f, 1f)
        val l = lIn.coerceIn(0f, 1f)
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (rp, gp, bp) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color.rgb(
            ((rp + m) * 255f).toInt().coerceIn(0, 255),
            ((gp + m) * 255f).toInt().coerceIn(0, 255),
            ((bp + m) * 255f).toInt().coerceIn(0, 255)
        )
    }

    private fun renderColorHarmonies(h: Float, s: Float, l: Float) {
        layoutColorHarmonies.removeAllViews()
        val groups = listOf(
            LangManager.tr("Bổ túc (tương phản)") to listOf(
                hslToRgbInt(h, s, l),
                hslToRgbInt(h + 180f, s, l)
            ),
            LangManager.tr("Tương đồng (dịu mắt)") to listOf(
                hslToRgbInt(h - 30f, s, l),
                hslToRgbInt(h, s, l),
                hslToRgbInt(h + 30f, s, l)
            ),
            LangManager.tr("Tam giác (cân bằng)") to listOf(
                hslToRgbInt(h, s, l),
                hslToRgbInt(h + 120f, s, l),
                hslToRgbInt(h + 240f, s, l)
            ),
            LangManager.tr("Đơn sắc (tối giản)") to listOf(
                hslToRgbInt(h, s, (l - 0.18f).coerceAtLeast(0.12f)),
                hslToRgbInt(h, s, l),
                hslToRgbInt(h, s, (l + 0.18f).coerceAtMost(0.90f))
            )
        )
        val dp = resources.displayMetrics.density
        groups.forEach { (title, colors) ->
            val label = TextView(this).apply {
                text = title
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
            }
            layoutColorHarmonies.addView(label)

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            colors.forEachIndexed { idx, col ->
                val hex = String.format(Locale.US, "#%06X", 0xFFFFFF and col)
                val lum = 0.299 * Color.red(col) + 0.587 * Color.green(col) + 0.114 * Color.blue(col)
                val tv = TextView(this).apply {
                    text = hex
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTextColor(if (lum > 145) Color.parseColor("#0F172A") else Color.WHITE)
                    val lp = LinearLayout.LayoutParams(0, (38 * dp).toInt(), 1f)
                    if (idx > 0) lp.marginStart = (6 * dp).toInt()
                    layoutParams = lp
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 10f * dp
                        setColor(col)
                        setStroke((1f * dp).toInt(), ContextCompat.getColor(this@MainActivity, R.color.card_stroke))
                    }
                    setOnClickListener { copyColorHexToClipboard(col) }
                }
                row.addView(tv)
            }
            layoutColorHarmonies.addView(row)
        }
    }


    private fun showSettingsDialog() {
        val en = LangManager.isEnglish
        val dp = resources.displayMetrics.density
        val cardBg = ContextCompat.getColor(this, R.color.card_bg)
        val innerBg = ContextCompat.getColor(this, R.color.surface_inner)
        val strokeCol = ContextCompat.getColor(this, R.color.card_stroke)
        val priText = ContextCompat.getColor(this, R.color.text_primary)
        val secText = ContextCompat.getColor(this, R.color.text_secondary)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * dp).toInt(), (18 * dp).toInt(), (18 * dp).toInt(), (14 * dp).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 20f * dp
                setColor(cardBg)
                setStroke((1 * dp).toInt(), strokeCol)
            }
        }

        val tvTitle = TextView(this).apply {
            text = if (en) "Settings" else "Cài đặt"
            setTextColor(priText)
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, (12 * dp).toInt())
        }
        root.addView(tvTitle)

        val dlg = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(root)
            .create()
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        fun addOption(title: String, subtitle: String, accentHex: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = 14f * dp
                    setColor(innerBg)
                    setStroke((1 * dp).toInt(), Color.parseColor(accentHex))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
                setOnClickListener {
                    buzzClick(light = true)
                    dlg.dismiss()
                    onClick()
                }
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = title
                setTextColor(priText)
                textSize = 14.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            textCol.addView(TextView(this).apply {
                text = subtitle
                setTextColor(secText)
                textSize = 11.5f
            })
            row.addView(textCol)
            row.addView(TextView(this).apply {
                text = "›"
                setTextColor(Color.parseColor(accentHex))
                textSize = 20f
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            root.addView(row)
        }

        addOption(
            title = if (en) "Appearance" else "Sáng / Tối",
            subtitle = if (isDarkMode) {
                if (en) "AMOLED Dark — tap to switch to Light" else "Tối AMOLED — nhấn để chuyển sang Sáng"
            } else {
                if (en) "Light — tap to switch to Dark" else "Sáng — nhấn để chuyển sang Tối AMOLED"
            },
            accentHex = "#F59E0B"
        ) {
            btnThemeToggle.performClick()
        }

        addOption(
            title = if (en) "Language" else "Ngôn ngữ",
            subtitle = if (en) "English — tap to switch to Vietnamese" else "Tiếng Việt — nhấn để chuyển sang English",
            accentHex = "#06B6D4"
        ) {
            btnLangToggle.performClick()
        }

        addOption(
            title = if (en) "Device Info" else "Thông tin máy",
            subtitle = if (en) "Hardware • Sensors" else "Phần cứng • Cảm biến",
            accentHex = "#64748B"
        ) {
            selectTab(15)
        }

        dlg.show()
    }

    private fun refreshReflexDotsMenu() {
        val isEn = LangManager.isEnglish
        val accentColor = ContextCompat.getColor(this, R.color.accent)
        val secColor = ContextCompat.getColor(this, R.color.btn_secondary)

        btnDotsDiffEasy.setBackgroundColor(if (dotsDiff == 0) accentColor else secColor)
        btnDotsDiffMed.setBackgroundColor(if (dotsDiff == 1) accentColor else secColor)
        btnDotsDiffHard.setBackgroundColor(if (dotsDiff == 2) accentColor else secColor)
        btnDotsMode20.setBackgroundColor(if (!dotsTimed) accentColor else secColor)
        btnDotsMode30.setBackgroundColor(if (dotsTimed) accentColor else secColor)

        tvDotsDiffDesc.text = when (dotsDiff) {
            0 -> if (isEn) "Large dot • no time limit per dot" else "Chấm lớn • không giới hạn mỗi chấm"
            2 -> if (isEn) "Small dot • 0.7s limit per dot" else "Chấm nhỏ • giới hạn 0,7 giây mỗi chấm"
            else -> if (isEn) "Normal dot • 1.1s limit per dot" else "Chấm vừa • giới hạn 1,1 giây mỗi chấm"
        }

        // Last run summary banner
        if (prefs.getBoolean("reflex_dots_last_has", false)) {
            val ld = prefs.getInt("reflex_dots_last_diff", 1)
            val lt = prefs.getBoolean("reflex_dots_last_timed", false)
            val lHits = prefs.getInt("reflex_dots_last_hits", 0)
            val lMiss = prefs.getInt("reflex_dots_last_misses", 0)
            val lAvg = prefs.getInt("reflex_dots_last_avg", 0)
            val lFast = prefs.getInt("reflex_dots_last_fastest", 0)
            val lRec = prefs.getBoolean("reflex_dots_last_record", false)
            val diffName = when (ld) {
                0 -> if (isEn) "Easy" else "Dễ"
                2 -> if (isEn) "Hard" else "Khó"
                else -> if (isEn) "Med" else "Vừa"
            }
            val modeName = if (lt) (if (isEn) "30s" else "30 giây") else (if (isEn) "20 Dots" else "20 điểm")
            tvDotsLastMain.text = if (lt) {
                if (isEn) "$lHits hits" else "$lHits điểm"
            } else {
                if (lAvg > 0) "${lAvg} ms" else "--"
            }
            val missNote = if (lMiss > 0) {
                if (isEn) " (no PB)" else " (có trượt — không tính PB)"
            } else ""
            tvDotsLastMeta.text = if (isEn) {
                "$diffName • $modeName • Fastest: ${lFast}ms • Miss: $lMiss$missNote"
            } else {
                "$diffName • $modeName • Nhanh nhất: ${lFast}ms • Trượt: $lMiss$missNote"
            }
            tvDotsLastBadge.visibility = if (lRec) View.VISIBLE else View.GONE
            cardF1DotsLast.visibility = View.VISIBLE
        } else {
            cardF1DotsLast.visibility = View.GONE
        }

        // PB table across all 3 difficulties × 2 modes
        fun fmt20(d: Int): String {
            val v = prefs.getInt("reflex_dots_best_c_$d", 0)
            return if (v in 1 until 99999) "${v} ms" else "--"
        }
        fun fmt30(d: Int): String {
            val v = prefs.getInt("reflex_dots_best_t_$d", 0)
            return if (v > 0) (if (isEn) "$v hits" else "$v điểm") else "--"
        }
        tvDotsPb20Easy.text = fmt20(0)
        tvDotsPb20Med.text = fmt20(1)
        tvDotsPb20Hard.text = fmt20(2)
        tvDotsPb30Easy.text = fmt30(0)
        tvDotsPb30Med.text = fmt30(1)
        tvDotsPb30Hard.text = fmt30(2)

        // Top 5 recent history
        val raw = prefs.getString("reflex_dots_recent", "") ?: ""
        val items = if (raw.isBlank()) emptyList() else raw.split(";").filter { it.isNotBlank() }.take(5)
        if (items.isEmpty()) {
            tvDotsRecentList.text = if (isEn) "No runs yet" else "Chưa có lượt chơi nào"
        } else {
            val lines = items.mapIndexed { idx, s ->
                val p = s.split("|")
                val d = p.getOrNull(0)?.toIntOrNull() ?: 1
                val t = (p.getOrNull(1)?.toIntOrNull() ?: 0) == 1
                val hits = p.getOrNull(2)?.toIntOrNull() ?: 0
                val misses = p.getOrNull(3)?.toIntOrNull() ?: 0
                val avg = p.getOrNull(4)?.toIntOrNull() ?: 0
                val isRec = (p.getOrNull(6)?.toIntOrNull() ?: 0) == 1
                val dLabel = when (d) {
                    0 -> if (isEn) "Easy" else "Dễ"
                    2 -> if (isEn) "Hard" else "Khó"
                    else -> if (isEn) "Med" else "Vừa"
                }
                val mLabel = if (t) (if (isEn) "30s" else "30g") else (if (isEn) "20d" else "20đ")
                val res = if (t) (if (isEn) "$hits hits" else "$hits điểm") else (if (avg > 0) "${avg}ms" else "--")
                val star = if (isRec) " ★" else ""
                if (isEn) "#${idx + 1}  $dLabel ($mLabel)  •  $res  •  Miss $misses$star"
                else "#${idx + 1}  $dLabel ($mLabel)  •  $res  •  Trượt $misses$star"
            }
            tvDotsRecentList.text = lines.joinToString("\n")
        }
    }

    private fun updatePremiumBadge(isHome: Boolean) {
        val unlocked = prefs.getBoolean("kt_premium_unlocked", false)
        val show = isHome && unlocked
        tvPremiumBadge.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            tvPremiumBadge.post {
                val w = tvPremiumBadge.paint.measureText(tvPremiumBadge.text.toString()).coerceAtLeast(1f)
                val colors = if (isDarkMode) {
                    intArrayOf(Color.parseColor("#FEF08A"), Color.parseColor("#F59E0B"), Color.parseColor("#D97706"))
                } else {
                    intArrayOf(Color.parseColor("#B8860B"), Color.parseColor("#EAB308"), Color.parseColor("#9A6B00"))
                }
                tvPremiumBadge.paint.shader = android.graphics.LinearGradient(
                    0f, 0f, w, 0f, colors, null, android.graphics.Shader.TileMode.CLAMP
                )
                tvPremiumBadge.invalidate()
            }
        }
    }

    private fun makeCenteredGoldStarBadge(sizeDp: Int, iconDp: Int): android.widget.FrameLayout {
        val dp = resources.displayMetrics.density
        val sizePx = (sizeDp * dp).toInt()
        val iconPx = (iconDp * dp).toInt()
        return android.widget.FrameLayout(this).apply {
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_badge_premium)
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            addView(android.widget.ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_star_premium)
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                layoutParams = android.widget.FrameLayout.LayoutParams(iconPx, iconPx, android.view.Gravity.CENTER)
            })
        }
    }

    private fun showSecretQuestionDialog() {
        val isEn = LangManager.isEnglish
        val dp = resources.displayMetrics.density
        val cardBg = ContextCompat.getColor(this, R.color.card_bg)
        val strokeCol = ContextCompat.getColor(this, R.color.card_stroke)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 20f * dp
                setColor(cardBg)
                setStroke((1 * dp).toInt(), strokeCol)
            }
            setPadding((22 * dp).toInt(), (24 * dp).toInt(), (22 * dp).toInt(), (20 * dp).toInt())
        }

        card.addView(makeCenteredGoldStarBadge(sizeDp = 54, iconDp = 26))

        val tvTitle = TextView(this).apply {
            text = if (isEn) "Secret Question" else "Câu hỏi bí mật"
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            gravity = android.view.Gravity.CENTER
            setPadding(0, (14 * dp).toInt(), 0, (6 * dp).toInt())
        }
        card.addView(tvTitle)

        val tvQuestion = TextView(this).apply {
            text = if (isEn) "Is Khanh Tuong handsome?" else "Khánh Tường có đẹp trai không?"
            textSize = 15.5f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            gravity = android.view.Gravity.CENTER
            setPadding(0, (2 * dp).toInt(), 0, (6 * dp).toInt())
        }
        card.addView(tvQuestion)

        val tvHint = TextView(this).apply {
            text = ""
            textSize = 12.5f
            setTextColor(Color.parseColor("#D4AF37"))
            gravity = android.view.Gravity.CENTER
            visibility = View.GONE
            setPadding(0, (2 * dp).toInt(), 0, (10 * dp).toInt())
        }
        card.addView(tvHint)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (14 * dp).toInt()
            }
        }

        var noTurnedToYes = false
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(card)
            .setCancelable(true)
            .create()

        val acceptAction = {
            buzzClick(light = false)
            prefs.edit().putBoolean("kt_premium_unlocked", true).apply()
            updatePremiumBadge(isHome = (currentTab == -1))
            dialog.dismiss()
            showPremiumThankYouDialog()
        }

        val btnYes = MaterialButton(this).apply {
            text = if (isEn) "Yes" else "Có"
            isAllCaps = false
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981"))
            cornerRadius = (12 * dp).toInt()
            insetTop = 0
            insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(0, (44 * dp).toInt(), 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener { acceptAction() }
        }

        val btnNo = MaterialButton(this).apply {
            text = if (isEn) "No" else "Không"
            isAllCaps = false
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this@MainActivity, R.color.btn_secondary)
            )
            cornerRadius = (12 * dp).toInt()
            insetTop = 0
            insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(0, (44 * dp).toInt(), 1f).apply {
                marginStart = (6 * dp).toInt()
            }
        }
        btnNo.setOnClickListener {
            if (!noTurnedToYes) {
                noTurnedToYes = true
                buzzClick(light = true)
                btnNo.text = if (isEn) "Yes" else "Có"
                btnNo.setTextColor(Color.WHITE)
                btnNo.setTypeface(null, android.graphics.Typeface.BOLD)
                btnNo.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981"))
                tvHint.text = if (isEn) {
                    "Oops, the No button switched itself to Yes! 😎"
                } else {
                    "Ủa nút Không tự biến thành Có mất rồi! 😎"
                }
                tvHint.visibility = View.VISIBLE
            } else {
                acceptAction()
            }
        }

        btnRow.addView(btnYes)
        btnRow.addView(btnNo)
        card.addView(btnRow)

        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    private fun showPremiumThankYouDialog() {
        val isEn = LangManager.isEnglish
        val dp = resources.displayMetrics.density
        val cardBg = ContextCompat.getColor(this, R.color.card_bg)
        val strokeCol = Color.parseColor(if (isDarkMode) "#80F59E0B" else "#73D4AF37")

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 20f * dp
                setColor(cardBg)
                setStroke((1 * dp).toInt(), strokeCol)
            }
            setPadding((24 * dp).toInt(), (24 * dp).toInt(), (24 * dp).toInt(), (20 * dp).toInt())
        }

        card.addView(makeCenteredGoldStarBadge(sizeDp = 58, iconDp = 28))

        val tvPill = TextView(this).apply {
            text = "PREMIUM UNLOCKED"
            textSize = 10.5f
            letterSpacing = 0.09f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor(if (isDarkMode) "#FDE047" else "#B8860B"))
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (14 * dp).toInt()
            }
        }
        card.addView(tvPill)

        val tvTitle = TextView(this).apply {
            text = if (isEn) "That's right!" else "Chuẩn rồi!"
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            gravity = android.view.Gravity.CENTER
            setPadding(0, (8 * dp).toInt(), 0, (4 * dp).toInt())
        }
        card.addView(tvTitle)

        val tvSig = TextView(this).apply {
            text = "Made by Khánh Tường • Tools Premium"
            textSize = 13.5f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
            gravity = android.view.Gravity.CENTER
            setPadding(0, (2 * dp).toInt(), 0, (18 * dp).toInt())
        }
        card.addView(tvSig)

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(card)
            .setCancelable(true)
            .create()

        val btnOk = MaterialButton(this).apply {
            text = if (isEn) "Awesome" else "Tuyệt vời"
            isAllCaps = false
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#3B2300"))
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#F59E0B"))
            cornerRadius = (12 * dp).toInt()
            insetTop = 0
            insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (44 * dp).toInt()
            )
            setOnClickListener { dialog.dismiss() }
        }
        card.addView(btnOk)

        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.show()
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun startCompassGps() {
        val isEn = LangManager.isEnglish
        if (!::tvCompassCoords.isInitialized) return
        if (!hasLocationPermission()) {
            tvCompassGpsAcc.text = if (isEn) "Permission" else "Cần quyền"
            tvCompassCoords.text = if (isEn) "Tap to grant Location access" else "Chạm để cấp quyền Vị trí"
            tvCompassCoordsHint.text = if (isEn) "Works 100% offline via GPS" else "Hoạt động 100% offline qua GPS"
            return
        }
        val last = try {
            val g = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val n = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            when {
                g != null && n != null -> if (g.time >= n.time) g else n
                else -> g ?: n
            }
        } catch (_: Exception) { null }
        if (last != null) updateCompassCoordsUi(last)
        if (compassGpsActive) return
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, 1500L, 1f, compassLocationListener, Looper.getMainLooper()
                )
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER, 3000L, 5f, compassLocationListener, Looper.getMainLooper()
                )
            }
            compassGpsActive = true
        } catch (_: Exception) {}
    }

    private fun stopCompassGps() {
        if (!compassGpsActive) return
        compassGpsActive = false
        try { locationManager.removeUpdates(compassLocationListener) } catch (_: Exception) {}
    }

    private fun updateCompassCoordsUi(loc: Location) {
        lastCompassLocation = loc
        val isEn = LangManager.isEnglish
        val latDir = if (loc.latitude >= 0) "N" else "S"
        val lonDir = if (loc.longitude >= 0) "E" else "W"
        tvCompassCoords.text = String.format(
            Locale.US,
            "%.5f° %s,  %.5f° %s",
            abs(loc.latitude), latDir, abs(loc.longitude), lonDir
        )
        tvCompassGpsAcc.text = if (loc.hasAccuracy()) {
            String.format(Locale.US, "±%.0f m", loc.accuracy)
        } else {
            "GPS"
        }
        val altPart = if (loc.hasAltitude()) {
            if (isEn) String.format(Locale.US, "Alt ~%.0f m • ", loc.altitude)
            else String.format(Locale.US, "Độ cao ~%.0f m • ", loc.altitude)
        } else ""
        tvCompassCoordsHint.text = altPart + (if (isEn) "Tap to copy coordinates" else "Chạm vào ô để sao chép tọa độ")
    }

    private fun animatePanelTransition(view: View, fromRight: Boolean) {
        val shift = (28f * resources.displayMetrics.density) * (if (fromRight) 1f else -0.7f)
        view.animate().cancel()
        view.translationX = shift
        view.alpha = if (fromRight) 0f else 0.85f
        view.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(if (fromRight) 210L else 170L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }
}
