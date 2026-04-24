package com.example.helloandroid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Region
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.annotation.ColorInt
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

class CropImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var originalBitmap: Bitmap? = null
    private val displayMatrix = Matrix()
    private val inverseMatrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var scaleGestureDetector: ScaleGestureDetector
    private var gestureDetector: GestureDetector

    private var scaleFactor = 1.0f
    private var minScale = 1.0f
    private var maxScale = 10.0f

    private var translateX = 0.0f
    private var translateY = 0.0f
    private var lastTouchX = 0.0f
    private var lastTouchY = 0.0f
    private var activePointerId = INVALID_POINTER_ID

    private var rotationDegrees = 0.0f
    private var initialRotation = 0.0f
    private var isRotationEnabled = true

    private val cropFrameRect = RectF()
    private val cropFramePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    @ColorInt
    private var overlayColor = 0x80000000.toInt()

    @ColorInt
    private var frameColor = 0xFFFFFFFF.toInt()

    private var frameStrokeWidth = 2.0f

    private var aspectRatioX = 1
    private var aspectRatioY = 1
    private var isFixedAspectRatio = false

    private var corners = FloatArray(8)
    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cornerRadius = 20f
    private var activeCorner = -1
    private var isDraggingFrame = false

    private var touchMode = TOUCH_MODE_NONE

    companion object {
        private const val INVALID_POINTER_ID = -1
        private const val TOUCH_MODE_NONE = 0
        private const val TOUCH_MODE_DRAG = 1
        private const val TOUCH_MODE_SCALE = 2
        private const val TOUCH_MODE_CROP = 3
        private const val TOUCH_MODE_ROTATE = 4
    }

    init {
        scaleGestureDetector = ScaleGestureDetector(context, ScaleListener())
        gestureDetector = GestureDetector(context, GestureListener())

        cropFramePaint.style = Paint.Style.STROKE
        cropFramePaint.color = frameColor
        cropFramePaint.strokeWidth = frameStrokeWidth

        cornerPaint.style = Paint.Style.FILL
        cornerPaint.color = frameColor

        overlayPaint.style = Paint.Style.FILL
        overlayPaint.color = overlayColor
    }

    fun setImageBitmap(bitmap: Bitmap?) {
        originalBitmap = bitmap
        resetTransform()
        invalidate()
    }

    fun setAspectRatio(aspectX: Int, aspectY: Int) {
        aspectRatioX = aspectX
        aspectRatioY = aspectY
        isFixedAspectRatio = aspectX > 0 && aspectY > 0
        updateCropFrame()
        invalidate()
    }

    fun setFixedAspectRatio(fixed: Boolean) {
        isFixedAspectRatio = fixed && aspectRatioX > 0 && aspectRatioY > 0
        updateCropFrame()
        invalidate()
    }

    fun setRotationEnabled(enabled: Boolean) {
        isRotationEnabled = enabled
    }

    fun rotate(degrees: Float) {
        rotationDegrees = (rotationDegrees + degrees) % 360
        if (rotationDegrees < 0) {
            rotationDegrees += 360
        }
        updateMatrix()
        invalidate()
    }

    fun rotate90Degrees() {
        rotate(90f)
    }

    fun rotateNegative90Degrees() {
        rotate(-90f)
    }

    fun getImageRotation(): Float {
        return rotationDegrees
    }

    fun resetRotation() {
        rotationDegrees = 0.0f
        updateMatrix()
        invalidate()
    }

    private fun resetTransform() {
        originalBitmap?.let { bitmap ->
            scaleFactor = 1.0f
            translateX = 0.0f
            translateY = 0.0f

            val viewWidth = width.toFloat()
            val viewHeight = height.toFloat()

            if (viewWidth > 0 && viewHeight > 0 && bitmap.width > 0 && bitmap.height > 0) {
                val bitmapWidth = bitmap.width.toFloat()
                val bitmapHeight = bitmap.height.toFloat()

                val scaleX = viewWidth / bitmapWidth
                val scaleY = viewHeight / bitmapHeight
                scaleFactor = min(scaleX, scaleY)

                minScale = scaleFactor
                maxScale = scaleFactor * 10

                translateX = (viewWidth - bitmapWidth * scaleFactor) / 2
                translateY = (viewHeight - bitmapHeight * scaleFactor) / 2
            }

            updateMatrix()
            updateCropFrame()
        }
    }

    private fun updateMatrix() {
        originalBitmap?.let { bitmap ->
            displayMatrix.reset()
            val bitmapWidth = bitmap.width.toFloat()
            val bitmapHeight = bitmap.height.toFloat()

            val centerX = translateX + bitmapWidth * scaleFactor / 2
            val centerY = translateY + bitmapHeight * scaleFactor / 2

            displayMatrix.postTranslate(translateX, translateY)
            displayMatrix.postScale(scaleFactor, scaleFactor, translateX, translateY)
            displayMatrix.postRotate(rotationDegrees, centerX, centerY)
            displayMatrix.invert(inverseMatrix)
        }
    }

    private fun updateCropFrame() {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()

        if (viewWidth <= 0 || viewHeight <= 0) return

        val margin = 40f
        val availableWidth = viewWidth - 2 * margin
        val availableHeight = viewHeight - 2 * margin

        if (isFixedAspectRatio && aspectRatioX > 0 && aspectRatioY > 0) {
            val targetRatio = aspectRatioX.toFloat() / aspectRatioY.toFloat()
            val availableRatio = availableWidth / availableHeight

            if (targetRatio > availableRatio) {
                cropFrameRect.left = margin
                cropFrameRect.right = viewWidth - margin
                val frameHeight = availableWidth / targetRatio
                cropFrameRect.top = (viewHeight - frameHeight) / 2
                cropFrameRect.bottom = cropFrameRect.top + frameHeight
            } else {
                cropFrameRect.top = margin
                cropFrameRect.bottom = viewHeight - margin
                val frameWidth = availableHeight * targetRatio
                cropFrameRect.left = (viewWidth - frameWidth) / 2
                cropFrameRect.right = cropFrameRect.left + frameWidth
            }
        } else {
            cropFrameRect.left = margin
            cropFrameRect.top = margin
            cropFrameRect.right = viewWidth - margin
            cropFrameRect.bottom = viewHeight - margin
        }

        updateCorners()
    }

    private fun updateCorners() {
        corners = floatArrayOf(
            cropFrameRect.left, cropFrameRect.top,
            cropFrameRect.right, cropFrameRect.top,
            cropFrameRect.left, cropFrameRect.bottom,
            cropFrameRect.right, cropFrameRect.bottom
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (originalBitmap != null) {
            resetTransform()
        } else {
            updateCropFrame()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        originalBitmap?.let { bitmap ->
            canvas.drawBitmap(bitmap, displayMatrix, paint)
        }

        drawCropOverlay(canvas)
        drawCropFrame(canvas)
        drawCorners(canvas)
    }

    private fun drawCropOverlay(canvas: Canvas) {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()

        canvas.save()
        canvas.clipRect(cropFrameRect, Region.Op.DIFFERENCE)
        canvas.drawRect(0f, 0f, viewWidth, viewHeight, overlayPaint)
        canvas.restore()
    }

    private fun drawCropFrame(canvas: Canvas) {
        canvas.drawRect(cropFrameRect, cropFramePaint)

        val midX = cropFrameRect.width() / 3
        val midY = cropFrameRect.height() / 3

        cropFramePaint.alpha = 0x80
        canvas.drawLine(
            cropFrameRect.left + midX, cropFrameRect.top,
            cropFrameRect.left + midX, cropFrameRect.bottom, cropFramePaint
        )
        canvas.drawLine(
            cropFrameRect.left + 2 * midX, cropFrameRect.top,
            cropFrameRect.left + 2 * midX, cropFrameRect.bottom, cropFramePaint
        )
        canvas.drawLine(
            cropFrameRect.left, cropFrameRect.top + midY,
            cropFrameRect.right, cropFrameRect.top + midY, cropFramePaint
        )
        canvas.drawLine(
            cropFrameRect.left, cropFrameRect.top + 2 * midY,
            cropFrameRect.right, cropFrameRect.top + 2 * midY, cropFramePaint
        )
        cropFramePaint.alpha = 0xFF
    }

    private fun drawCorners(canvas: Canvas) {
        for (i in 0 until 4) {
            val x = corners[i * 2]
            val y = corners[i * 2 + 1]
            canvas.drawCircle(x, y, cornerRadius, cornerPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val pointerId = event.getPointerId(pointerIndex)

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y

                activeCorner = getTouchedCorner(x, y)
                if (activeCorner >= 0) {
                    touchMode = TOUCH_MODE_CROP
                    lastTouchX = x
                    lastTouchY = y
                } else {
                    val isImageZoomed = scaleFactor > minScale * 1.01f
                    
                    if (isImageZoomed) {
                        touchMode = TOUCH_MODE_DRAG
                        isDraggingFrame = false
                    } else {
                        if (isPointInCropFrame(x, y)) {
                            touchMode = TOUCH_MODE_DRAG
                            isDraggingFrame = true
                        } else {
                            touchMode = TOUCH_MODE_DRAG
                            isDraggingFrame = false
                        }
                    }
                    
                    lastTouchX = x
                    lastTouchY = y
                    activePointerId = pointerId
                }
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointerIndex == 1) {
                    if (isRotationEnabled) {
                        touchMode = TOUCH_MODE_ROTATE
                        initialRotation = getAngleBetweenPointers(event)
                    } else {
                        touchMode = TOUCH_MODE_SCALE
                    }
                    activePointerId = pointerId
                }
            }

            MotionEvent.ACTION_MOVE -> {
                when (touchMode) {
                    TOUCH_MODE_CROP -> {
                        val x = event.x
                        val y = event.y
                        handleCropResize(x, y)
                        lastTouchX = x
                        lastTouchY = y
                        invalidate()
                    }

                    TOUCH_MODE_SCALE -> {
                        scaleGestureDetector.onTouchEvent(event)
                    }

                    TOUCH_MODE_ROTATE -> {
                        if (event.pointerCount >= 2) {
                            val currentRotation = getAngleBetweenPointers(event)
                            val deltaRotation = currentRotation - initialRotation
                            rotationDegrees += deltaRotation
                            if (rotationDegrees < 0) {
                                rotationDegrees += 360
                            } else if (rotationDegrees >= 360) {
                                rotationDegrees -= 360
                            }
                            initialRotation = currentRotation
                            updateMatrix()
                            scaleGestureDetector.onTouchEvent(event)
                            invalidate()
                        }
                    }

                    TOUCH_MODE_DRAG -> {
                        if (isDraggingFrame) {
                            val dx = event.x - lastTouchX
                            val dy = event.y - lastTouchY
                            moveCropFrame(dx, dy)
                        } else {
                            val dx = event.x - lastTouchX
                            val dy = event.y - lastTouchY
                            translateX += dx
                            translateY += dy
                            updateMatrix()
                        }
                        lastTouchX = event.x
                        lastTouchY = event.y
                        invalidate()
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touchMode = TOUCH_MODE_NONE
                activePointerId = INVALID_POINTER_ID
                activeCorner = -1
                isDraggingFrame = false
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (pointerId == activePointerId) {
                    val newPointerIndex = if (pointerIndex == 0) 1 else 0
                    lastTouchX = event.getX(newPointerIndex)
                    lastTouchY = event.getY(newPointerIndex)
                    activePointerId = event.getPointerId(newPointerIndex)
                }
            }
        }

        return true
    }

    private fun getAngleBetweenPointers(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    private fun getTouchedCorner(x: Float, y: Float): Int {
        for (i in 0 until 4) {
            val cx = corners[i * 2]
            val cy = corners[i * 2 + 1]
            if (Math.hypot((x - cx).toDouble(), (y - cy).toDouble()) <= cornerRadius * 2) {
                return i
            }
        }
        return -1
    }

    private fun isPointInCropFrame(x: Float, y: Float): Boolean {
        return x >= cropFrameRect.left && x <= cropFrameRect.right &&
               y >= cropFrameRect.top && y <= cropFrameRect.bottom
    }

    private fun handleCropResize(x: Float, y: Float) {
        val dx = x - lastTouchX
        val dy = y - lastTouchY

        val minFrameSize = 100f
        val margin = 20f

        when (activeCorner) {
            0 -> {
                if (isFixedAspectRatio) {
                    val ratio = aspectRatioX.toFloat() / aspectRatioY.toFloat()
                    val newLeft = max(margin, cropFrameRect.left + dx)
                    val newTop = max(margin, cropFrameRect.top + dy)
                    val newRight = cropFrameRect.right
                    val newBottom = cropFrameRect.bottom

                    val widthFromRight = newRight - newLeft
                    val heightFromBottom = newBottom - newTop

                    if (widthFromRight / ratio <= heightFromBottom) {
                        cropFrameRect.left = newLeft
                        cropFrameRect.top = newBottom - widthFromRight / ratio
                    } else {
                        cropFrameRect.top = newTop
                        cropFrameRect.left = newRight - heightFromBottom * ratio
                    }
                } else {
                    cropFrameRect.left = max(margin, cropFrameRect.left + dx)
                    cropFrameRect.top = max(margin, cropFrameRect.top + dy)
                }
            }

            1 -> {
                if (isFixedAspectRatio) {
                    val ratio = aspectRatioX.toFloat() / aspectRatioY.toFloat()
                    val newRight = min(width - margin, cropFrameRect.right + dx)
                    val newTop = max(margin, cropFrameRect.top + dy)
                    val newLeft = cropFrameRect.left
                    val newBottom = cropFrameRect.bottom

                    val widthFromLeft = newRight - newLeft
                    val heightFromBottom = newBottom - newTop

                    if (widthFromLeft / ratio <= heightFromBottom) {
                        cropFrameRect.right = newRight
                        cropFrameRect.top = newBottom - widthFromLeft / ratio
                    } else {
                        cropFrameRect.top = newTop
                        cropFrameRect.right = newLeft + heightFromBottom * ratio
                    }
                } else {
                    cropFrameRect.right = min(width - margin, cropFrameRect.right + dx)
                    cropFrameRect.top = max(margin, cropFrameRect.top + dy)
                }
            }

            2 -> {
                if (isFixedAspectRatio) {
                    val ratio = aspectRatioX.toFloat() / aspectRatioY.toFloat()
                    val newLeft = max(margin, cropFrameRect.left + dx)
                    val newBottom = min(height - margin, cropFrameRect.bottom + dy)
                    val newRight = cropFrameRect.right
                    val newTop = cropFrameRect.top

                    val widthFromRight = newRight - newLeft
                    val heightFromTop = newBottom - newTop

                    if (widthFromRight / ratio <= heightFromTop) {
                        cropFrameRect.left = newLeft
                        cropFrameRect.bottom = newTop + widthFromRight / ratio
                    } else {
                        cropFrameRect.bottom = newBottom
                        cropFrameRect.left = newRight - heightFromTop * ratio
                    }
                } else {
                    cropFrameRect.left = max(margin, cropFrameRect.left + dx)
                    cropFrameRect.bottom = min(height - margin, cropFrameRect.bottom + dy)
                }
            }

            3 -> {
                if (isFixedAspectRatio) {
                    val ratio = aspectRatioX.toFloat() / aspectRatioY.toFloat()
                    val newRight = min(width - margin, cropFrameRect.right + dx)
                    val newBottom = min(height - margin, cropFrameRect.bottom + dy)
                    val newLeft = cropFrameRect.left
                    val newTop = cropFrameRect.top

                    val widthFromLeft = newRight - newLeft
                    val heightFromTop = newBottom - newTop

                    if (widthFromLeft / ratio <= heightFromTop) {
                        cropFrameRect.right = newRight
                        cropFrameRect.bottom = newTop + widthFromLeft / ratio
                    } else {
                        cropFrameRect.bottom = newBottom
                        cropFrameRect.right = newLeft + heightFromTop * ratio
                    }
                } else {
                    cropFrameRect.right = min(width - margin, cropFrameRect.right + dx)
                    cropFrameRect.bottom = min(height - margin, cropFrameRect.bottom + dy)
                }
            }
        }

        if (cropFrameRect.width() < minFrameSize) {
            when (activeCorner) {
                0, 2 -> cropFrameRect.left = cropFrameRect.right - minFrameSize
                1, 3 -> cropFrameRect.right = cropFrameRect.left + minFrameSize
            }
        }

        if (cropFrameRect.height() < minFrameSize) {
            when (activeCorner) {
                0, 1 -> cropFrameRect.top = cropFrameRect.bottom - minFrameSize
                2, 3 -> cropFrameRect.bottom = cropFrameRect.top + minFrameSize
            }
        }

        updateCorners()
    }

    private fun moveCropFrame(dx: Float, dy: Float) {
        val margin = 20f

        cropFrameRect.left += dx
        cropFrameRect.top += dy
        cropFrameRect.right += dx
        cropFrameRect.bottom += dy

        if (cropFrameRect.left < margin) {
            val diff = margin - cropFrameRect.left
            cropFrameRect.left += diff
            cropFrameRect.right += diff
        }
        if (cropFrameRect.top < margin) {
            val diff = margin - cropFrameRect.top
            cropFrameRect.top += diff
            cropFrameRect.bottom += diff
        }
        if (cropFrameRect.right > width - margin) {
            val diff = cropFrameRect.right - (width - margin)
            cropFrameRect.left -= diff
            cropFrameRect.right -= diff
        }
        if (cropFrameRect.bottom > height - margin) {
            val diff = cropFrameRect.bottom - (height - margin)
            cropFrameRect.top -= diff
            cropFrameRect.bottom -= diff
        }

        updateCorners()
    }

    fun getCroppedBitmap(): Bitmap? {
        originalBitmap?.let { bitmap ->
            if (rotationDegrees == 0f) {
                return internalGetCroppedBitmap()
            }

            val savedScaleFactor = scaleFactor
            val savedTranslateX = translateX
            val savedTranslateY = translateY
            val savedRotation = rotationDegrees
            val savedMinScale = minScale
            val savedMaxScale = maxScale

            try {
                val isSwapped = (rotationDegrees % 180 != 0f)
                
                if (isSwapped) {
                    return getCroppedBitmapWithSwappedDimensions(bitmap)
                } else {
                    val rotatedBitmap = getRotatedBitmap(bitmap) ?: return null
                    originalBitmap = rotatedBitmap
                    rotationDegrees = 0f
                    updateMatrix()
                    val result = internalGetCroppedBitmap()
                    return result
                }
            } finally {
                originalBitmap = bitmap
                scaleFactor = savedScaleFactor
                translateX = savedTranslateX
                translateY = savedTranslateY
                rotationDegrees = savedRotation
                minScale = savedMinScale
                maxScale = savedMaxScale
                updateMatrix()
            }
        }
        return null
    }

    private fun getCroppedBitmapWithSwappedDimensions(bitmap: Bitmap): Bitmap? {
        val originalW = bitmap.width.toFloat()
        val originalH = bitmap.height.toFloat()
        
        val rotatedBitmap = getRotatedBitmap(bitmap) ?: return null
        val rotatedW = rotatedBitmap.width.toFloat()
        val rotatedH = rotatedBitmap.height.toFloat()
        
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        
        val savedScaleFactor = scaleFactor
        val savedTranslateX = translateX
        val savedTranslateY = translateY
        val savedRotation = rotationDegrees
        
        try {
            originalBitmap = rotatedBitmap
            rotationDegrees = 0f
            
            val originalDisplayWidth = originalW * savedScaleFactor
            val originalDisplayHeight = originalH * savedScaleFactor
            
            val isRotated90 = (savedRotation % 360 == 90f || savedRotation % 360 == -270f)
            val isRotated270 = (savedRotation % 360 == 270f || savedRotation % 360 == -90f)
            
            val newScale: Float
            val newTranslateX: Float
            val newTranslateY: Float
            
            if (isRotated90 || isRotated270) {
                newScale = savedScaleFactor
                
                val originalCenterX = savedTranslateX + originalDisplayWidth / 2
                val originalCenterY = savedTranslateY + originalDisplayHeight / 2
                
                val rotatedDisplayWidth = rotatedW * newScale
                val rotatedDisplayHeight = rotatedH * newScale
                
                newTranslateX = originalCenterX - rotatedDisplayWidth / 2
                newTranslateY = originalCenterY - rotatedDisplayHeight / 2
            } else {
                newScale = savedScaleFactor
                newTranslateX = savedTranslateX
                newTranslateY = savedTranslateY
            }
            
            scaleFactor = newScale
            translateX = newTranslateX
            translateY = newTranslateY
            
            minScale = min(viewWidth / rotatedW, viewHeight / rotatedH)
            maxScale = minScale * 10
            
            updateMatrix()
            updateCropFrame()
            
            return internalGetCroppedBitmap()
        } finally {
            originalBitmap = bitmap
            scaleFactor = savedScaleFactor
            translateX = savedTranslateX
            translateY = savedTranslateY
            rotationDegrees = savedRotation
            updateMatrix()
        }
    }

    private fun internalGetCroppedBitmap(): Bitmap? {
        originalBitmap?.let { bitmap ->
            val srcRectF = RectF()
            inverseMatrix.mapRect(srcRectF, cropFrameRect)

            val left = max(0f, srcRectF.left).toInt()
            val top = max(0f, srcRectF.top).toInt()
            val width = min((srcRectF.right - srcRectF.left).toInt(), bitmap.width - left)
            val height = min((srcRectF.bottom - srcRectF.top).toInt(), bitmap.height - top)

            if (width > 0 && height > 0) {
                return Bitmap.createBitmap(bitmap, left, top, width, height)
            }
        }
        return null
    }

    private fun getRotatedBitmap(bitmap: Bitmap): Bitmap? {
        return try {
            val matrix = Matrix()
            matrix.postRotate(rotationDegrees)
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(scaleGestureDetector: ScaleGestureDetector): Boolean {
            val scaleFactorTemp = scaleGestureDetector.scaleFactor
            val newScale = scaleFactor * scaleFactorTemp

            if (newScale in minScale..maxScale) {
                scaleFactor = newScale
                updateMatrix()
                invalidate()
            }
            return true
        }
    }

    private inner class GestureListener : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            resetTransform()
            invalidate()
            return true
        }
    }
}
