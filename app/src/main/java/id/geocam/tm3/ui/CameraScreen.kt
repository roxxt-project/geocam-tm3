package id.geocam.tm3.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.location.Location
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.geocam.tm3.CoordinateFormat
import id.geocam.tm3.SettingsStore
import id.geocam.tm3.StampSettings
import id.geocam.tm3.geo.Tm3
import id.geocam.tm3.location.AddressLookup
import id.geocam.tm3.location.CompassTracker
import id.geocam.tm3.location.LocationTracker
import id.geocam.tm3.stamp.Format
import id.geocam.tm3.stamp.PhotoSaver
import id.geocam.tm3.stamp.StampInput
import id.geocam.tm3.stamp.StampLocation
import id.geocam.tm3.stamp.SurveyLog
import id.geocam.tm3.stamp.SurveyRecord
import id.geocam.tm3.stamp.isMockCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong

/** Space kept free for the bottom shutter dock. */
private val DOCK_RESERVE = 116.dp

/**
 * Maps the sensor angle to the nearest quarter turn, with ±30° hysteresis so the HUD
 * does not flicker when the phone is held near 45°. Returns null inside the dead zone.
 */
private fun quarterOf(degrees: Int): Int? =
    listOf(0, 90, 180, 270).firstOrNull { centre ->
        abs(((degrees - centre + 540) % 360) - 180) <= 30
    }

@Composable
fun CameraScreen(
    onRegisterVolumeShutter: (((() -> Boolean)?) -> Unit) = {},
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val store = remember { SettingsStore(appContext) }
    var settings by remember { mutableStateOf(store.load()) }
    var location by remember { mutableStateOf<Location?>(null) }
    var address by remember { mutableStateOf<String?>(null) }
    var azimuth by remember { mutableStateOf<Float?>(null) }
    var locationOff by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var lastUri by remember { mutableStateOf<Uri?>(null) }
    var lastThumb by remember { mutableStateOf<Bitmap?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showQuickNote by remember { mutableStateOf(false) }
    var showQrModal by remember { mutableStateOf(false) }
    var surveyLogCount by remember { mutableIntStateOf(0) }
    // HUD rotation in degrees: 0 portrait, -90 / 90 landscape, 180 upside down.
    var hudRotation by remember { mutableFloatStateOf(0f) }
    val flashAnim = remember { Animatable(0f) }

    // Camera controls state
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var flashState by remember { mutableStateOf(FlashState.OFF) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(1f) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }

    // Load recorded survey point count and latest gallery thumbnail off main thread.
    LaunchedEffect(Unit) {
        val (count, latest) = withContext(Dispatchers.IO) {
            SurveyLog.count(appContext) to PhotoSaver.loadLatestThumbnail(appContext)
        }
        surveyLogCount = count
        if (latest != null && lastThumb == null) {
            lastUri = latest.uri
            lastThumb = latest.thumbnail
        } else {
            latest?.thumbnail?.recycle()
        }
    }

    // ---- Camera ----
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
    }
    val imageCapture = remember(settings.photoResolution) {
        val res = settings.photoResolution
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(ImageCapture.FLASH_MODE_OFF)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(res.width, res.height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                    )
                    .build(),
            )
            .build()
    }
    val worker = remember { Executors.newSingleThreadExecutor() }
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

    fun applyFlash(state: FlashState, camera: Camera? = boundCamera) {
        flashState = state
        when (state) {
            FlashState.OFF -> {
                camera?.cameraControl?.enableTorch(false)
                imageCapture.flashMode = ImageCapture.FLASH_MODE_OFF
            }
            FlashState.AUTO -> {
                camera?.cameraControl?.enableTorch(false)
                imageCapture.flashMode = ImageCapture.FLASH_MODE_AUTO
            }
            FlashState.ON -> {
                camera?.cameraControl?.enableTorch(false)
                imageCapture.flashMode = ImageCapture.FLASH_MODE_ON
            }
            FlashState.TORCH -> {
                imageCapture.flashMode = ImageCapture.FLASH_MODE_OFF
                camera?.cameraControl?.enableTorch(true)
            }
        }
    }

    fun applyZoom(target: Float) {
        val cam = boundCamera ?: return
        val clamped = target.coerceIn(minZoomRatio, maxZoomRatio)
        zoomRatio = clamped
        cam.cameraControl.setZoomRatio(clamped)
    }

    DisposableEffect(lifecycleOwner, imageCapture) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build(),
                )
                .build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            try {
                provider.unbindAll()
                // Bind directly without portrait ViewPort so both portrait & landscape keep full 4:3 FOV.
                val cam = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                )
                boundCamera = cam
                hasFlash = cam.cameraInfo.hasFlashUnit()
                val zs = cam.cameraInfo.zoomState.value
                minZoomRatio = zs?.minZoomRatio ?: 1f
                maxZoomRatio = zs?.maxZoomRatio ?: 1f
                zoomRatio = zs?.zoomRatio ?: 1f
                if (hasFlash) applyFlash(flashState, cam)
            } catch (_: Exception) {
                scope.launch { snackbar.showSnackbar("Kamera tidak bisa dibuka") }
            }
        }, mainExecutor)
        onDispose {
            boundCamera = null
            runCatching { if (future.isDone) future.get().unbindAll() }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            worker.shutdown()
            lastThumb?.recycle()
            lastThumb = null
        }
    }

    // Auto-hide focus reticle shortly after tapping.
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(1_100L)
            focusPoint = null
        }
    }

    // ---- Optional Compass ----
    val compass = remember { CompassTracker(appContext) }
    LifecycleStartEffect(settings.showCompass) {
        if (settings.showCompass && compass.isAvailable) {
            compass.setDeviceRotation(hudRotation)
            compass.start { azimuth = it }
        } else {
            azimuth = null
        }
        onStopOrDispose {
            compass.stop()
            azimuth = null
        }
    }

    // The activity stays portrait; HUD, photo rotation, and compass follow how the phone is held.
    DisposableEffect(imageCapture) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(degrees: Int) {
                if (degrees == ORIENTATION_UNKNOWN) return
                val quarter = quarterOf(degrees) ?: return
                imageCapture.targetRotation = when (quarter) {
                    90 -> Surface.ROTATION_270
                    180 -> Surface.ROTATION_180
                    270 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                val newHudRot = when (quarter) {
                    90 -> -90f
                    180 -> 180f
                    270 -> 90f
                    else -> 0f
                }
                hudRotation = newHudRot
                compass.setDeviceRotation(newHudRot)
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }

    // ---- Location: high-frequency GNSS with inverse-variance filtering ----
    val tracker = remember { LocationTracker(appContext) }
    LifecycleStartEffect(Unit) {
        tracker.start(
            onUpdate = { fix -> location = fix },
            onProviderStateChanged = { enabled -> locationOff = !enabled },
        )
        onStopOrDispose { tracker.stop() }
    }

    // Address: look up again only after moving ~50 m, so lookups don't pile up every second.
    val cell = location?.let { (it.latitude * 2000).roundToLong() to (it.longitude * 2000).roundToLong() }
    LaunchedEffect(cell, settings.showAddress) {
        val fix = location
        if (!settings.showAddress || fix == null) {
            address = null
            return@LaunchedEffect
        }
        address = AddressLookup.lookup(appContext, fix.latitude, fix.longitude)
    }

    fun updateSettings(next: StampSettings) {
        settings = next
        store.save(next)
    }

    fun cycleCoordinateFormat() {
        val entries = CoordinateFormat.entries
        val next = entries[(settings.coordinateFormat.ordinal + 1) % entries.size]
        updateSettings(settings.copy(coordinateFormat = next))
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // ---- Instant Capture (no accuracy gate) ----
    fun capture() {
        if (busy) return
        busy = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            flashAnim.snapTo(0.65f)
            flashAnim.animateTo(0f, tween(220))
        }
        val currentSettings = settings
        val input = StampInput(
            timeMillis = System.currentTimeMillis(),
            location = StampLocation.from(location),
            address = if (currentSettings.showAddress) address else null,
            note = currentSettings.note,
            coordinateFormat = currentSettings.coordinateFormat,
            decimalComma = currentSettings.decimalComma,
            showElevation = currentSettings.showElevation,
            showQrCode = currentSettings.showQrCode,
            azimuthDegrees = if (currentSettings.showCompass) azimuth else null,
        )
        imageCapture.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val result = runCatching {
                    val jpeg = image.use { proxy ->
                        val buffer = proxy.planes[0].buffer
                        ByteArray(buffer.remaining()).also { buffer.get(it) } to proxy.imageInfo.rotationDegrees
                    }
                    val saved = PhotoSaver.save(appContext, jpeg.first, jpeg.second, input)
                    runCatching {
                        SurveyLog.append(appContext, SurveyRecord.fromCapture(saved.fileName, input))
                    }
                    saved
                }
                mainExecutor.execute {
                    busy = false
                    result.onSuccess { saved ->
                        val previousThumb = lastThumb
                        lastUri = saved.uri
                        lastThumb = saved.thumbnail
                        previousThumb?.recycle()
                        surveyLogCount += 1
                        if (currentSettings.autoIncrementNote && currentSettings.note.isNotBlank()) {
                            updateSettings(currentSettings.copy(note = Format.incrementNote(currentSettings.note)))
                        }
                        scope.launch { snackbar.showSnackbar("Tersimpan › DCIM/${PhotoSaver.FOLDER}") }
                    }.onFailure { err ->
                        scope.launch { snackbar.showSnackbar("Gagal menyimpan: ${err.message ?: "kesalahan tidak dikenal"}") }
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                mainExecutor.execute {
                    busy = false
                    scope.launch { snackbar.showSnackbar("Gagal mengambil foto") }
                }
            }
        })
    }

    // Hardware Volume Up / Down shutter (active only when no modal dialog is open).
    DisposableEffect(showSettings, showQuickNote, showQrModal, busy) {
        onRegisterVolumeShutter {
            if (!showSettings && !showQuickNote && !showQrModal && !busy) {
                capture()
                true
            } else {
                false
            }
        }
        onDispose { onRegisterVolumeShutter(null) }
    }

    fun shareExported(exported: SurveyLog.Exported) {
        val uri = exported.uri ?: return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = exported.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, exported.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Bagikan ${exported.fileName}"))
        }
    }

    fun openLastPhoto() {
        val intent = lastUri
            ?.let { Intent(Intent.ACTION_VIEW).setDataAndType(it, "image/jpeg") }
            ?: Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("Tidak ada aplikasi galeri") }
        }
    }

    val tm3Zone = location?.let { Tm3.zoneFor(it.longitude)?.name }
    val zoneLabel = when {
        settings.coordinateFormat == CoordinateFormat.WGS84_ONLY -> "WGS 84"
        tm3Zone != null -> "TM-3 · $tm3Zone"
        location != null -> "WGS 84"
        else -> "TM-3 BPN"
    }
    val iconRotation by animateFloatAsState(hudRotation, tween(280), label = "icons")

    // ---- Full-Bleed Viewfinder + Architectural Dock Layout ----
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasDark)
            .pointerInput(boundCamera) {
                detectTapGestures { offset ->
                    val cam = boundCamera ?: return@detectTapGestures
                    focusPoint = offset
                    val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                    val action = FocusMeteringAction.Builder(
                        point,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                    )
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build()
                    cam.cameraControl.startFocusAndMetering(action)
                }
            }
            .pointerInput(boundCamera) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) applyZoom(zoomRatio * zoom)
                }
            },
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        if (settings.showGrid) {
            ViewfinderGuides(Modifier.fillMaxSize())
        }
        focusPoint?.let { FocusReticle(point = it) }
        if (flashAnim.value > 0f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAnim.value)))
        }

        // HUD: rotates smoothly with device orientation
        AnimatedContent(
            targetState = hudRotation,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(110)) },
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            label = "hud",
        ) { rotation ->
            RotatedFrame(rotation, Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(reserveDock(rotation))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    TopCameraBar(
                        zoneLabel = zoneLabel,
                        isMock = location?.isMockCompat() == true,
                        locationOff = locationOff,
                        hasFlash = hasFlash,
                        flashState = flashState,
                        showGrid = settings.showGrid,
                        onCycleFormat = ::cycleCoordinateFormat,
                        onCycleFlash = { applyFlash(flashState.next()) },
                        onToggleGrid = { updateSettings(settings.copy(showGrid = !settings.showGrid)) },
                        onOpenSettings = { showSettings = true },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )

                    // Bottom-left WYSIWYG coordinate strip (tap to open Google Maps QR modal)
                    BottomCoordinateStrip(
                        location = location,
                        address = if (settings.showAddress) address else null,
                        coordinateFormat = settings.coordinateFormat,
                        decimalComma = settings.decimalComma,
                        showElevation = settings.showElevation,
                        azimuthDegrees = if (settings.showCompass) azimuth else null,
                        locationOff = locationOff,
                        note = settings.note,
                        onOpenQr = { if (location != null) showQrModal = true },
                        modifier = Modifier.align(Alignment.BottomStart),
                    )

                    // Bottom-right thumb zoom pill
                    ZoomPill(
                        zoomRatio = zoomRatio,
                        maxZoomRatio = maxZoomRatio,
                        onSelectZoom = ::applyZoom,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        }

        // Architectural Matte Shutter Dock
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(DockScrim)
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(color = BorderHairline, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumbnail(lastThumb, Modifier.rotate(iconRotation), onClick = ::openLastPhoto)
                InstantShutter(busy = busy, onClick = ::capture)
                QuickNoteButton(
                    hasNote = settings.note.isNotBlank(),
                    modifier = Modifier.rotate(iconRotation),
                    onClick = { showQuickNote = true },
                )
            }
        }

        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 128.dp),
        )
    }

    if (showQuickNote) {
        QuickNoteDialog(
            initialNote = settings.note,
            initialAutoIncrement = settings.autoIncrementNote,
            onDismiss = { showQuickNote = false },
            onSave = { newNote, autoInc ->
                updateSettings(settings.copy(note = newNote, autoIncrementNote = autoInc))
                showQuickNote = false
            },
        )
    }

    val fixForQr = location
    if (showQrModal && fixForQr != null) {
        QrLocationDialog(
            location = fixForQr,
            decimalComma = settings.decimalComma,
            onCopied = {
                showQrModal = false
                scope.launch { snackbar.showSnackbar("Koordinat & tautan Google Maps disalin") }
            },
            onDismiss = { showQrModal = false },
        )
    }

    if (showSettings) {
        SettingsDialog(
            initial = settings,
            hasCompass = compass.isAvailable,
            surveyLogCount = surveyLogCount,
            onExportCsv = {
                scope.launch {
                    val res = withContext(Dispatchers.IO) { runCatching { SurveyLog.exportCsv(appContext) } }
                    showSettings = false
                    res.onSuccess { exported ->
                        snackbar.showSnackbar("Diekspor › Downloads/GeoCam/${exported.fileName}")
                        shareExported(exported)
                    }.onFailure { err ->
                        snackbar.showSnackbar("Gagal ekspor CSV: ${err.message ?: "kesalahan"}")
                    }
                }
            },
            onExportGeoJson = {
                scope.launch {
                    val res = withContext(Dispatchers.IO) { runCatching { SurveyLog.exportGeoJson(appContext) } }
                    showSettings = false
                    res.onSuccess { exported ->
                        snackbar.showSnackbar("Diekspor › Downloads/GeoCam/${exported.fileName}")
                        shareExported(exported)
                    }.onFailure { err ->
                        snackbar.showSnackbar("Gagal ekspor GeoJSON: ${err.message ?: "kesalahan"}")
                    }
                }
            },
            onClearLog = {
                scope.launch {
                    withContext(Dispatchers.IO) { SurveyLog.clear(appContext) }
                    surveyLogCount = 0
                    snackbar.showSnackbar("Log survei dikosongkan")
                }
            },
            onDismiss = { showSettings = false },
            onSave = {
                updateSettings(it)
                showSettings = false
            },
        )
    }
}

/** Keeps HUD content clear of the shutter dock, whichever frame side the physical bottom maps to. */
private fun reserveDock(rotation: Float): Modifier = when (rotation) {
    90f -> Modifier.absolutePadding(right = DOCK_RESERVE)
    -90f -> Modifier.absolutePadding(left = DOCK_RESERVE)
    180f -> Modifier.absolutePadding(top = DOCK_RESERVE)
    else -> Modifier.absolutePadding(bottom = DOCK_RESERVE)
}
