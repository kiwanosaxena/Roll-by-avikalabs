package com.avikalabs.roll.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.service.wallpaper.WallpaperService
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.SurfaceHolder
import com.avikalabs.roll.data.model.WallpaperTarget
import com.avikalabs.roll.data.repository.RollRepository
import com.avikalabs.roll.receiver.UnlockReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

class RollLiveWallpaperService : WallpaperService() {

    private var unlockReceiver: UnlockReceiver? = null

    override fun onCreate() {
        super.onCreate()
        registerUnlockReceiver()
    }

    override fun onDestroy() {
        unregisterUnlockReceiver()
        super.onDestroy()
    }

    private fun registerUnlockReceiver() {
        if (unlockReceiver == null) {
            val receiver = UnlockReceiver()
            val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    registerReceiver(receiver, filter)
                }
                unlockReceiver = receiver
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun unregisterUnlockReceiver() {
        unlockReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            unlockReceiver = null
        }
    }

    override fun onCreateEngine(): Engine = RollEngine()

    inner class RollEngine : Engine() {

        private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        private val repository by lazy { RollRepository.getInstance(applicationContext) }

        // All drawing happens on this one background thread, so the main thread (which must
        // answer touches within a few seconds) never waits for a photo to be drawn.
        private val renderThread = HandlerThread("RollWallpaperRender").apply { start() }
        private val renderDispatcher = Handler(renderThread.looper).asCoroutineDispatcher()

        // Guards the surface: drawing and surface destruction never overlap.
        private val surfaceLock = Any()
        @Volatile private var surfaceReady = false
        @Volatile private var drawHolder: SurfaceHolder? = null
        // Android's guidance: don't draw while the wallpaper is hidden (it can stall waiting for a buffer)
        @Volatile private var visibleNow = true
        @Volatile private var surfaceWidth = 0
        @Volatile private var surfaceHeight = 0

        // The photo on screen, already shrunk and cropped to exactly the surface size.
        @Volatile private var frameBitmap: Bitmap? = null
        @Volatile private var frameUri: String? = null
        @Volatile private var frameWidth = 0
        @Volatile private var frameHeight = 0
        @Volatile private var hasPhotos = false

        private val gestureDetector by lazy {
            GestureDetector(this@RollLiveWallpaperService, object : GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (isPreview) return false // never advance during system live-wallpaper preview

                    serviceScope.launch(Dispatchers.IO) {
                        val doubleTapEnabled = repository.isHomeDoubleTapEnabledSync()
                        if (!doubleTapEnabled) return@launch

                        val items = repository.getItemsByTargetSync(WallpaperTarget.HOME)
                        if (items.isEmpty()) return@launch

                        // Advance rotation without resetting running schedule per PRD §7.5
                        repository.advanceRotation(WallpaperTarget.HOME, isScheduledTrigger = false)
                    }
                    return true
                }
            })
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            // Enable touch events for double-tap gesture
            setTouchEventsEnabled(true)
            observeWallpaperChanges()
        }

        private fun observeWallpaperChanges() {
            serviceScope.launch {
                combine(
                    repository.getItems(WallpaperTarget.HOME),
                    repository.getRotationConfig(WallpaperTarget.HOME)
                ) { items, config ->
                    Pair(items, config)
                }.collectLatest { (items, config) ->
                    if (items.isNotEmpty()) {
                        hasPhotos = true
                        val currentIndex = config?.currentIndex?.coerceIn(0, items.size - 1) ?: 0
                        loadAndRender(items[currentIndex].uri)
                    } else {
                        hasPhotos = false
                        frameBitmap = null
                        frameUri = null
                        requestDraw()
                    }
                }
            }
        }

        /** Size to prepare photos at: the real wallpaper surface, or the screen until it is known. */
        private fun targetSize(): Pair<Int, Int> {
            if (surfaceWidth > 0 && surfaceHeight > 0) return Pair(surfaceWidth, surfaceHeight)
            val metrics = resources.displayMetrics
            return Pair(metrics.widthPixels, metrics.heightPixels)
        }

        private suspend fun loadAndRender(uri: String) {
            val (width, height) = targetSize()
            if (uri == frameUri && frameBitmap != null && frameWidth == width && frameHeight == height) {
                requestDraw() // already prepared at this size: just draw it
                return
            }

            // Shrink and crop ONCE, in the background, to exactly the surface size
            val bitmap = withContext(Dispatchers.IO) {
                WallpaperApplier.loadScreenSizedBitmap(applicationContext, uri, width, height)
            }

            if (bitmap == null) {
                // Photo was deleted or can't be opened: keep showing the last good photo instead of a black screen
                requestDraw()
                return
            }
            frameBitmap = bitmap
            frameUri = uri
            frameWidth = width
            frameHeight = height
            requestDraw()
        }

        private fun requestDraw() {
            serviceScope.launch(renderDispatcher) { drawFrame() }
        }

        /** Re-prepare the current photo for a new surface size, or just redraw it. */
        private fun refreshForSurface() {
            val uri = frameUri
            if (uri != null && (frameWidth != surfaceWidth || frameHeight != surfaceHeight)) {
                serviceScope.launch { loadAndRender(uri) }
            } else {
                requestDraw()
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            gestureDetector.onTouchEvent(event)
            super.onTouchEvent(event)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            synchronized(surfaceLock) {
                drawHolder = holder
                surfaceReady = true
            }
            requestDraw()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            synchronized(surfaceLock) {
                drawHolder = holder
                surfaceWidth = width
                surfaceHeight = height
                surfaceReady = true
            }
            refreshForSurface()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            // Waits only for a draw already in progress (a quick 1:1 copy), then stops drawing
            synchronized(surfaceLock) {
                surfaceReady = false
                drawHolder = null
            }
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            visibleNow = visible
            if (visible) {
                // When returning to visible, make sure the latest photo is shown (cheap if already prepared)
                serviceScope.launch {
                    val items = withContext(Dispatchers.IO) { repository.getItemsByTargetSync(WallpaperTarget.HOME) }
                    val config = withContext(Dispatchers.IO) { repository.getRotationConfigSync(WallpaperTarget.HOME) }
                    if (items.isNotEmpty()) {
                        val currentIndex = config?.currentIndex?.coerceIn(0, items.size - 1) ?: 0
                        loadAndRender(items[currentIndex].uri)
                    } else {
                        requestDraw()
                    }
                }
            }
        }

        /** Runs on the render thread only. */
        private fun drawFrame() {
            synchronized(surfaceLock) {
                if (!surfaceReady || !visibleNow) return
                val holder = drawHolder ?: return
                var canvas: Canvas? = null
                try {
                    canvas = holder.lockCanvas() ?: return
                    val bitmap = frameBitmap
                    if (bitmap != null && !bitmap.isRecycled) {
                        if (bitmap.width == canvas.width && bitmap.height == canvas.height) {
                            // Normal case: photo was prepared at exactly this size, a fast copy
                            canvas.drawBitmap(bitmap, 0f, 0f, null)
                        } else {
                            // Surface size changed since the photo was prepared: scale this one frame
                            val scale = max(canvas.width / bitmap.width.toFloat(), canvas.height / bitmap.height.toFloat())
                            val w = bitmap.width * scale
                            val h = bitmap.height * scale
                            val left = (canvas.width - w) / 2f
                            val top = (canvas.height - h) / 2f
                            canvas.drawBitmap(bitmap, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
                        }
                    } else {
                        // Sleek dark fallback if no photos configured yet
                        canvas.drawColor(Color.parseColor("#10151D"))
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    if (canvas != null) {
                        try {
                            holder.unlockCanvasAndPost(canvas)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }
        }

        override fun onDestroy() {
            serviceScope.cancel()
            synchronized(surfaceLock) { surfaceReady = false }
            renderThread.quitSafely()
            frameBitmap = null
            super.onDestroy()
        }
    }
}
