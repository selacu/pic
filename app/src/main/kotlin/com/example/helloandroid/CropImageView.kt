package com.example.helloandroid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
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
import kotlin.math.sqrt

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
    
    private var perspectiveMode = PERSPECTIVE_MODE_NONE
    private val perspectiveMatrix = Matrix()
    private val inversePerspectiveMatrix = Matrix()
    
    private val originalImageCorners = FloatArray(8)
    private val transformedImageCorners = FloatArray(8)
    private val perspectiveHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val perspectiveHandleRadius = 25f
    private var activePerspectiveHandle = -1
    private val perspectiveLinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    
    private var operationMode = OPERATION_MODE_ALL
    
    private var brightness: Float = 0f
    private val brightnessPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val brightnessMatrix = ColorMatrix()
    
    private var saturation: Float = 0f
    private val saturationMatrix = ColorMatrix()
    
    private var warmth: Float = 0f
    private val warmthMatrix = ColorMatrix()
    
    private var grayscale: Float = 0f
    private val grayscaleMatrix = ColorMatrix()
    
    private val colorAdjustmentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colorAdjustmentMatrix = ColorMatrix()
    
    private var eraserSize: Float = DEFAULT_ERASER_SIZE
    private val eraserStrokes = mutableListOf<EraserStroke>()
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var currentEraserPath: Path? = null
    private var currentEraserPoints: MutableList<Float>? = null
    private var lastEraserX: Float = 0f
    private var lastEraserY: Float = 0f
    
    private data class EraserStroke(
        val path: Path,
        val points: List<Float>,
        val size: Float
    )
    
    private var drawSize: Float = DEFAULT_DRAW_SIZE
    private var drawColor: Int = DEFAULT_DRAW_COLOR
    private val drawStrokes = mutableListOf<DrawStroke>()
    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var currentDrawPath: Path? = null
    private var currentDrawPoints: MutableList<Float>? = null
    private var lastDrawX: Float = 0f
    private var lastDrawY: Float = 0f
    
    private data class DrawStroke(
        val path: Path,
        val points: List<Float>,
        val size: Float,
        val color: Int
    )
    
    private data class TextBox(
        var x: Float = 0f,
        var y: Float = 0f,
        var text: String = "请输入文字",
        var textSize: Float = 30f,
        var fontStyle: Int = 0,
        var textColor: Int = 0xFFFFFFFF.toInt(),
        var backgroundColor: Int = 0x80000000.toInt(),
        var width: Float = 0f,
        var height: Float = 0f
    )
    
    private var currentTextBox: TextBox? = null
    private var confirmedTextBoxes = mutableListOf<TextBox>()
    private var isDraggingTextBox = false
    private var lastTextTouchX = 0f
    private var lastTextTouchY = 0f
    
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textFramePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textConfirmPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    
    private var currentFilter = FILTER_NONE
    private var previewFilterBitmap: Bitmap? = null
    private val filterPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vintageMatrix = ColorMatrix()
    
    private var magicWandTolerance = DEFAULT_TOLERANCE
    private var magicWandSelection: BooleanArray? = null
    private var magicWandPreviewBitmap: Bitmap? = null
    private val magicWandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val magicWandOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    
    private var magicWandScaleRatio = 1.0f
    private var magicWandScaledBitmap: Bitmap? = null
    private var magicWandScaledSelection: BooleanArray? = null

    companion object {
        private const val INVALID_POINTER_ID = -1
        private const val TOUCH_MODE_NONE = 0
        private const val TOUCH_MODE_DRAG = 1
        private const val TOUCH_MODE_SCALE = 2
        private const val TOUCH_MODE_CROP = 3
        private const val TOUCH_MODE_ROTATE = 4
        private const val TOUCH_MODE_PERSPECTIVE = 5
        
        const val PERSPECTIVE_MODE_NONE = 0
        const val PERSPECTIVE_MODE_FREE = 1
        const val PERSPECTIVE_MODE_HORIZONTAL = 2
        const val PERSPECTIVE_MODE_VERTICAL = 3
        const val PERSPECTIVE_MODE_CENTER = 4
        
        const val OPERATION_MODE_ALL = 0
        const val OPERATION_MODE_CROP = 1
        const val OPERATION_MODE_ROTATE = 2
        const val OPERATION_MODE_PERSPECTIVE = 3
        const val OPERATION_MODE_BRIGHTNESS = 4
        const val OPERATION_MODE_COLOR = 5
        const val OPERATION_MODE_ERASER = 6
        const val OPERATION_MODE_TEXT = 7
        const val OPERATION_MODE_FILTER = 8
        const val OPERATION_MODE_DRAW = 9
        const val OPERATION_MODE_MAGIC_WAND = 10
        
        private const val TOUCH_MODE_MAGIC_WAND = 9
        
        const val MIN_TOLERANCE = 5f
        const val MAX_TOLERANCE = 100f
        const val DEFAULT_TOLERANCE = 30f
        
        private const val MAGIC_WAND_MAX_SIZE = 600
        private const val MAGIC_WAND_QUEUE_INITIAL_CAPACITY = 1024
        
        const val FILTER_NONE = 0
        const val FILTER_GAUSSIAN_BLUR = 1
        const val FILTER_VINTAGE = 2
        const val FILTER_FISHEYE = 3
        
        const val MIN_BRIGHTNESS = -100f
        const val MAX_BRIGHTNESS = 100f
        const val DEFAULT_BRIGHTNESS = 0f
        
        const val MIN_SATURATION = -100f
        const val MAX_SATURATION = 100f
        const val DEFAULT_SATURATION = 0f
        
        const val MIN_WARMTH = -100f
        const val MAX_WARMTH = 100f
        const val DEFAULT_WARMTH = 0f
        
        const val MIN_GRAYSCALE = 0f
        const val MAX_GRAYSCALE = 100f
        const val DEFAULT_GRAYSCALE = 0f
        
        const val MIN_ERASER_SIZE = 5f
        const val MAX_ERASER_SIZE = 100f
        const val DEFAULT_ERASER_SIZE = 20f
        
        const val MIN_DRAW_SIZE = 5f
        const val MAX_DRAW_SIZE = 100f
        const val DEFAULT_DRAW_SIZE = 20f
        const val DEFAULT_DRAW_COLOR = 0xFFFF0000.toInt()
        
        private const val TOUCH_MODE_ERASER = 6
        private const val TOUCH_MODE_TEXT = 7
        private const val TOUCH_MODE_DRAW = 8
        
        const val FONT_STYLE_NORMAL = 0
        const val FONT_STYLE_BOLD = 1
        const val FONT_STYLE_ITALIC = 2
        const val FONT_STYLE_BOLD_ITALIC = 3
        const val FONT_STYLE_MONOSPACE = 4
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
        
        perspectiveHandlePaint.style = Paint.Style.FILL
        perspectiveHandlePaint.color = 0xFFFF6B6B.toInt()
        
        perspectiveLinePaint.style = Paint.Style.STROKE
        perspectiveLinePaint.color = 0xFFFF6B6B.toInt()
        perspectiveLinePaint.strokeWidth = 2f
        
        eraserPaint.style = Paint.Style.FILL
        eraserPaint.color = 0xFFFFFFFF.toInt()
        eraserPaint.isAntiAlias = true
        
        textPaint.textSize = 30f
        textPaint.color = 0xFFFFFFFF.toInt()
        textPaint.isAntiAlias = true
        
        textFramePaint.style = Paint.Style.STROKE
        textFramePaint.color = 0xFFFFFFFF.toInt()
        textFramePaint.strokeWidth = 2f
        textFramePaint.isAntiAlias = true
        
        textBackgroundPaint.style = Paint.Style.FILL
        textBackgroundPaint.color = 0x80000000.toInt()
        textBackgroundPaint.isAntiAlias = true
        
        textConfirmPaint.style = Paint.Style.FILL
        textConfirmPaint.color = 0xFF4CAF50.toInt()
        textConfirmPaint.isAntiAlias = true
        
        magicWandPaint.style = Paint.Style.FILL
        magicWandPaint.isAntiAlias = true
        magicWandPaint.isFilterBitmap = true
        
        magicWandOverlayPaint.style = Paint.Style.FILL
        magicWandOverlayPaint.color = 0x80FF4081.toInt()
        magicWandOverlayPaint.isAntiAlias = true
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
    
    fun setPerspectiveMode(mode: Int) {
        perspectiveMode = mode
        if (mode == PERSPECTIVE_MODE_NONE) {
            resetPerspective()
        } else {
            updateImageCorners()
        }
        invalidate()
    }
    
    fun getPerspectiveMode(): Int {
        return perspectiveMode
    }
    
    fun resetPerspective() {
        perspectiveMode = PERSPECTIVE_MODE_NONE
        perspectiveMatrix.reset()
        inversePerspectiveMatrix.reset()
        updateImageCorners()
        invalidate()
    }
    
    fun isPerspectiveEnabled(): Boolean {
        return perspectiveMode != PERSPECTIVE_MODE_NONE
    }
    
    fun setOperationMode(mode: Int) {
        operationMode = mode
        invalidate()
    }
    
    fun getOperationMode(): Int {
        return operationMode
    }
    
    fun resetOperationMode() {
        operationMode = OPERATION_MODE_ALL
        invalidate()
    }
    
    fun setBrightness(value: Float) {
        brightness = value.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        updateBrightnessMatrix()
        invalidate()
    }
    
    fun getBrightness(): Float {
        return brightness
    }
    
    fun resetBrightness() {
        brightness = DEFAULT_BRIGHTNESS
        updateBrightnessMatrix()
        invalidate()
    }
    
    fun setSaturation(value: Float) {
        saturation = value.coerceIn(MIN_SATURATION, MAX_SATURATION)
        updateSaturationMatrix()
        updateColorAdjustmentMatrix()
        invalidate()
    }
    
    fun getSaturation(): Float {
        return saturation
    }
    
    fun resetSaturation() {
        saturation = DEFAULT_SATURATION
        updateSaturationMatrix()
        updateColorAdjustmentMatrix()
        invalidate()
    }
    
    private fun updateSaturationMatrix() {
        saturationMatrix.reset()
        if (saturation != 0f) {
            val sat = 1f + saturation / 100f
            val invSat = 1f - sat
            val R = 0.213f
            val G = 0.715f
            val B = 0.072f
            
            saturationMatrix.set(floatArrayOf(
                R * invSat + sat, G * invSat, B * invSat, 0f, 0f,
                R * invSat, G * invSat + sat, B * invSat, 0f, 0f,
                R * invSat, G * invSat, B * invSat + sat, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
        }
    }
    
    fun setWarmth(value: Float) {
        warmth = value.coerceIn(MIN_WARMTH, MAX_WARMTH)
        updateWarmthMatrix()
        updateColorAdjustmentMatrix()
        invalidate()
    }
    
    fun getWarmth(): Float {
        return warmth
    }
    
    fun resetWarmth() {
        warmth = DEFAULT_WARMTH
        updateWarmthMatrix()
        updateColorAdjustmentMatrix()
        invalidate()
    }
    
    private fun updateWarmthMatrix() {
        warmthMatrix.reset()
        if (warmth != 0f) {
            val adjustedWarmth = warmth / 100f
            
            val rScale = 1f + adjustedWarmth * 0.5f
            val gScale = 1f
            val bScale = 1f - adjustedWarmth * 0.5f
            
            warmthMatrix.setScale(rScale, gScale, bScale, 1f)
        }
    }
    
    fun setGrayscale(value: Float) {
        grayscale = value.coerceIn(MIN_GRAYSCALE, MAX_GRAYSCALE)
        updateGrayscaleMatrix()
        updateColorAdjustmentMatrix()
        invalidate()
    }
    
    fun getGrayscale(): Float {
        return grayscale
    }
    
    fun resetGrayscale() {
        grayscale = DEFAULT_GRAYSCALE
        updateGrayscaleMatrix()
        updateColorAdjustmentMatrix()
        invalidate()
    }
    
    private fun updateGrayscaleMatrix() {
        grayscaleMatrix.reset()
        if (grayscale != 0f) {
            val grayFactor = grayscale / 100f
            val R = 0.213f
            val G = 0.715f
            val B = 0.072f
            
            grayscaleMatrix.set(floatArrayOf(
                (1f - grayFactor) + R * grayFactor, G * grayFactor, B * grayFactor, 0f, 0f,
                R * grayFactor, (1f - grayFactor) + G * grayFactor, B * grayFactor, 0f, 0f,
                R * grayFactor, G * grayFactor, (1f - grayFactor) + B * grayFactor, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            ))
        }
    }
    
    private fun updateColorAdjustmentMatrix() {
        colorAdjustmentMatrix.reset()
        
        if (saturation != 0f) {
            colorAdjustmentMatrix.postConcat(saturationMatrix)
        }
        if (warmth != 0f) {
            colorAdjustmentMatrix.postConcat(warmthMatrix)
        }
        if (grayscale != 0f) {
            colorAdjustmentMatrix.postConcat(grayscaleMatrix)
        }
        
        colorAdjustmentPaint.colorFilter = ColorMatrixColorFilter(colorAdjustmentMatrix)
    }
    
    fun resetColorAdjustments() {
        saturation = DEFAULT_SATURATION
        warmth = DEFAULT_WARMTH
        grayscale = DEFAULT_GRAYSCALE
        updateSaturationMatrix()
        updateWarmthMatrix()
        updateGrayscaleMatrix()
        updateColorAdjustmentMatrix()
        invalidate()
    }
    
    fun setEraserSize(size: Float) {
        eraserSize = size.coerceIn(MIN_ERASER_SIZE, MAX_ERASER_SIZE)
        invalidate()
    }
    
    fun getEraserSize(): Float {
        return eraserSize
    }
    
    fun resetEraserSize() {
        eraserSize = DEFAULT_ERASER_SIZE
        invalidate()
    }
    
    fun resetEraser() {
        eraserStrokes.clear()
        currentEraserPath = null
        currentEraserPoints = null
        invalidate()
    }
    
    fun getBitmapWithEraser(): Bitmap? {
        originalBitmap?.let { bitmap ->
            if (eraserStrokes.isEmpty() && currentEraserPath == null) {
                return bitmap
            }
            return applyEraserToBitmap(bitmap)
        }
        return null
    }
    
    fun setDrawSize(size: Float) {
        drawSize = size.coerceIn(MIN_DRAW_SIZE, MAX_DRAW_SIZE)
        invalidate()
    }
    
    fun getDrawSize(): Float {
        return drawSize
    }
    
    fun setDrawColor(color: Int) {
        drawColor = color
        invalidate()
    }
    
    fun getDrawColor(): Int {
        return drawColor
    }
    
    fun resetDraw() {
        drawStrokes.clear()
        currentDrawPath = null
        currentDrawPoints = null
        invalidate()
    }
    
    fun getBitmapWithDraw(): Bitmap? {
        originalBitmap?.let { bitmap ->
            if (drawStrokes.isEmpty()) {
                return bitmap
            }
            return applyDrawToBitmap(bitmap)
        }
        return null
    }
    
    fun createTextBox() {
        currentTextBox = TextBox(
            x = width / 2f,
            y = height / 2f,
            text = "请输入文字",
            textSize = 30f,
            fontStyle = FONT_STYLE_NORMAL
        )
        invalidate()
    }
    
    fun setTextContent(text: String) {
        currentTextBox?.let { textBox ->
            textBox.text = text
            invalidate()
        }
    }
    
    fun setTextSize(size: Float) {
        currentTextBox?.let { textBox ->
            textBox.textSize = size
            invalidate()
        }
    }
    
    fun setFontStyle(style: Int) {
        currentTextBox?.let { textBox ->
            textBox.fontStyle = style.coerceIn(0, 4)
            invalidate()
        }
    }
    
    fun confirmTextEdit() {
        currentTextBox?.let { textBox ->
            confirmedTextBoxes.add(textBox)
            currentTextBox = null
            invalidate()
        }
    }
    
    fun cancelTextEdit() {
        currentTextBox = null
        invalidate()
    }
    
    fun resetText() {
        confirmedTextBoxes.clear()
        currentTextBox = null
        invalidate()
    }
    
    fun getBitmapWithText(): Bitmap? {
        originalBitmap?.let { bitmap ->
            if (confirmedTextBoxes.isEmpty()) {
                return bitmap
            }
            return applyTextToBitmap(bitmap)
        }
        return null
    }
    
    private fun applyTextToBitmap(bitmap: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        
        val scaleValues = FloatArray(9)
        displayMatrix.getValues(scaleValues)
        val scaleX = Math.abs(scaleValues[Matrix.MSCALE_X])
        val scaleY = Math.abs(scaleValues[Matrix.MSCALE_Y])
        val averageScale = (scaleX + scaleY) / 2
        
        for (textBox in confirmedTextBoxes) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            applyFontStyle(textPaint, textBox.fontStyle)
            textPaint.textSize = if (averageScale > 0) textBox.textSize / averageScale else textBox.textSize
            textPaint.color = textBox.textColor
            
            val textBounds = android.graphics.Rect()
            textPaint.getTextBounds(textBox.text, 0, textBox.text.length, textBounds)
            
            val padding = if (averageScale > 0) 20f / averageScale else 20f
            val textWidth = textBounds.width() + padding * 2
            val textHeight = textBounds.height() + padding * 2
            
            val transformedPoints = floatArrayOf(textBox.x, textBox.y)
            inverseMatrix.mapPoints(transformedPoints)
            
            val bitmapX = transformedPoints[0]
            val bitmapY = transformedPoints[1]
            
            val left = bitmapX - textWidth / 2
            val top = bitmapY - textHeight / 2
            val right = left + textWidth
            val bottom = top + textHeight
            
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            bgPaint.style = Paint.Style.FILL
            bgPaint.color = textBox.backgroundColor
            
            canvas.drawRect(left, top, right, bottom, bgPaint)
            
            val textDrawX = bitmapX - textBounds.exactCenterX()
            val textDrawY = bitmapY - textBounds.exactCenterY()
            canvas.drawText(textBox.text, textDrawX, textDrawY, textPaint)
        }
        
        return result
    }
    
    private fun applyEraserToBitmap(bitmap: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        
        val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        eraserPaint.style = Paint.Style.STROKE
        eraserPaint.strokeCap = Paint.Cap.ROUND
        eraserPaint.strokeJoin = Paint.Join.ROUND
        eraserPaint.color = 0xFFFFFFFF.toInt()
        eraserPaint.isAntiAlias = true
        
        val scaleValues = FloatArray(9)
        displayMatrix.getValues(scaleValues)
        val scaleX = scaleValues[Matrix.MSCALE_X]
        val scaleY = scaleValues[Matrix.MSCALE_Y]
        val averageScale = (Math.abs(scaleX) + Math.abs(scaleY)) / 2
        
        for (stroke in eraserStrokes) {
            val transformedPath = Path()
            stroke.path.transform(inverseMatrix, transformedPath)
            
            eraserPaint.strokeWidth = if (averageScale > 0) stroke.size / averageScale else stroke.size
            canvas.drawPath(transformedPath, eraserPaint)
        }
        
        currentEraserPath?.let { path ->
            val transformedPath = Path()
            path.transform(inverseMatrix, transformedPath)
            
            eraserPaint.strokeWidth = if (averageScale > 0) eraserSize / averageScale else eraserSize
            canvas.drawPath(transformedPath, eraserPaint)
        }
        
        return result
    }
    
    private fun applyDrawToBitmap(bitmap: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawPaint.style = Paint.Style.STROKE
        drawPaint.strokeCap = Paint.Cap.ROUND
        drawPaint.strokeJoin = Paint.Join.ROUND
        drawPaint.isAntiAlias = true
        
        val scaleValues = FloatArray(9)
        displayMatrix.getValues(scaleValues)
        val scaleX = scaleValues[Matrix.MSCALE_X]
        val scaleY = scaleValues[Matrix.MSCALE_Y]
        val averageScale = (Math.abs(scaleX) + Math.abs(scaleY)) / 2
        
        for (stroke in drawStrokes) {
            val transformedPath = Path()
            stroke.path.transform(inverseMatrix, transformedPath)
            
            drawPaint.strokeWidth = if (averageScale > 0) stroke.size / averageScale else stroke.size
            drawPaint.color = stroke.color
            canvas.drawPath(transformedPath, drawPaint)
        }
        
        return result
    }
    
    private fun updateBrightnessMatrix() {
        brightnessMatrix.reset()
        if (brightness != 0f) {
            val adjustedBrightness = brightness / 100f * 255f
            brightnessMatrix.set(floatArrayOf(
                1f, 0f, 0f, 0f, adjustedBrightness,
                0f, 1f, 0f, 0f, adjustedBrightness,
                0f, 0f, 1f, 0f, adjustedBrightness,
                0f, 0f, 0f, 1f, 0f
            ))
        }
        brightnessPaint.colorFilter = ColorMatrixColorFilter(brightnessMatrix)
    }

    private fun resetTransform() {
        originalBitmap?.let { bitmap ->
            scaleFactor = 1.0f
            translateX = 0.0f
            translateY = 0.0f
            perspectiveMatrix.reset()
            inversePerspectiveMatrix.reset()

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

                translateX = viewWidth / 2
                translateY = viewHeight / 2
            }

            updateMatrix()
            updateCropFrame()
            updateImageCorners()
        }
    }
    
    private fun updateImageCorners() {
        originalBitmap?.let { bitmap ->
            val bitmapWidth = bitmap.width.toFloat()
            val bitmapHeight = bitmap.height.toFloat()
            
            originalImageCorners[0] = 0f
            originalImageCorners[1] = 0f
            originalImageCorners[2] = bitmapWidth
            originalImageCorners[3] = 0f
            originalImageCorners[4] = 0f
            originalImageCorners[5] = bitmapHeight
            originalImageCorners[6] = bitmapWidth
            originalImageCorners[7] = bitmapHeight
            
            val tempMatrix = Matrix()
            tempMatrix.set(displayMatrix)
            tempMatrix.postConcat(perspectiveMatrix)
            tempMatrix.mapPoints(transformedImageCorners, originalImageCorners)
        }
    }

    private fun updateMatrix() {
        originalBitmap?.let { bitmap ->
            displayMatrix.reset()
            val bitmapWidth = bitmap.width.toFloat()
            val bitmapHeight = bitmap.height.toFloat()

            val originalCenterX = bitmapWidth / 2
            val originalCenterY = bitmapHeight / 2

            displayMatrix.postTranslate(-originalCenterX, -originalCenterY)
            displayMatrix.postScale(scaleFactor, scaleFactor)
            displayMatrix.postRotate(rotationDegrees)
            displayMatrix.postTranslate(translateX, translateY)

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

    private fun getDrawPaint(): Paint {
        return if (brightness != 0f) brightnessPaint else paint
    }
    
    private fun getColorAdjustmentPaint(): Paint {
        return if (saturation != 0f || warmth != 0f || grayscale != 0f) colorAdjustmentPaint else paint
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        originalBitmap?.let { bitmap ->
            when (operationMode) {
                OPERATION_MODE_ALL -> {
                    if (perspectiveMode != PERSPECTIVE_MODE_NONE) {
                        val tempMatrix = Matrix()
                        tempMatrix.set(displayMatrix)
                        tempMatrix.postConcat(perspectiveMatrix)
                        canvas.drawBitmap(bitmap, tempMatrix, getDrawPaint())
                        drawPerspectiveHandles(canvas)
                    } else {
                        canvas.drawBitmap(bitmap, displayMatrix, getDrawPaint())
                        drawCropOverlay(canvas)
                        drawCropFrame(canvas)
                        drawCorners(canvas)
                    }
                }
                OPERATION_MODE_CROP -> {
                    canvas.drawBitmap(bitmap, displayMatrix, getDrawPaint())
                    drawCropOverlay(canvas)
                    drawCropFrame(canvas)
                    drawCorners(canvas)
                }
                OPERATION_MODE_ROTATE -> {
                    canvas.drawBitmap(bitmap, displayMatrix, getDrawPaint())
                }
                OPERATION_MODE_PERSPECTIVE -> {
                    if (perspectiveMode != PERSPECTIVE_MODE_NONE) {
                        val tempMatrix = Matrix()
                        tempMatrix.set(displayMatrix)
                        tempMatrix.postConcat(perspectiveMatrix)
                        canvas.drawBitmap(bitmap, tempMatrix, getDrawPaint())
                        drawPerspectiveHandles(canvas)
                    } else {
                        canvas.drawBitmap(bitmap, displayMatrix, getDrawPaint())
                    }
                }
                OPERATION_MODE_BRIGHTNESS -> {
                    canvas.drawBitmap(bitmap, displayMatrix, getDrawPaint())
                }
                OPERATION_MODE_COLOR -> {
                    canvas.drawBitmap(bitmap, displayMatrix, getColorAdjustmentPaint())
                }
                OPERATION_MODE_ERASER -> {
                    canvas.drawBitmap(bitmap, displayMatrix, paint)
                    drawEraserPaths(canvas)
                }
                OPERATION_MODE_TEXT -> {
                    canvas.drawBitmap(bitmap, displayMatrix, paint)
                    drawTextBoxes(canvas)
                }
                OPERATION_MODE_FILTER -> {
                    drawFilteredBitmap(canvas, bitmap)
                }
                OPERATION_MODE_DRAW -> {
                    canvas.drawBitmap(bitmap, displayMatrix, paint)
                    drawDrawPaths(canvas)
                }
                OPERATION_MODE_MAGIC_WAND -> {
                    drawMagicWandPreview(canvas, bitmap)
                }
            }
        }
        
        if (operationMode != OPERATION_MODE_TEXT && confirmedTextBoxes.isNotEmpty()) {
            drawConfirmedTextBoxes(canvas)
        }
    }
    
    private fun drawMagicWandPreview(canvas: Canvas, bitmap: Bitmap) {
        magicWandPreviewBitmap?.let { previewBitmap ->
            canvas.drawBitmap(previewBitmap, displayMatrix, magicWandPaint)
        } ?: run {
            canvas.drawBitmap(bitmap, displayMatrix, paint)
        }
    }
    
    private fun drawFilteredBitmap(canvas: Canvas, bitmap: Bitmap) {
        when (currentFilter) {
            FILTER_GAUSSIAN_BLUR -> {
                previewFilterBitmap?.let { filteredBitmap ->
                    canvas.drawBitmap(filteredBitmap, displayMatrix, filterPaint)
                } ?: run {
                    canvas.drawBitmap(bitmap, displayMatrix, paint)
                }
            }
            FILTER_VINTAGE -> {
                filterPaint.colorFilter = ColorMatrixColorFilter(vintageMatrix)
                canvas.drawBitmap(bitmap, displayMatrix, filterPaint)
            }
            FILTER_FISHEYE -> {
                previewFilterBitmap?.let { filteredBitmap ->
                    canvas.drawBitmap(filteredBitmap, displayMatrix, filterPaint)
                } ?: run {
                    canvas.drawBitmap(bitmap, displayMatrix, paint)
                }
            }
            else -> {
                canvas.drawBitmap(bitmap, displayMatrix, paint)
            }
        }
    }
    
    private fun drawEraserPaths(canvas: Canvas) {
        for (stroke in eraserStrokes) {
            drawEraserStroke(canvas, stroke)
        }
        
        currentEraserPath?.let { path ->
            drawEraserPath(canvas, path, eraserSize)
        }
    }
    
    private fun drawDrawPaths(canvas: Canvas) {
        for (stroke in drawStrokes) {
            drawDrawStroke(canvas, stroke)
        }
        
        currentDrawPath?.let { path ->
            drawDrawPath(canvas, path, drawSize, drawColor)
        }
    }
    
    private fun drawTextBoxes(canvas: Canvas) {
        for (textBox in confirmedTextBoxes) {
            drawTextBox(canvas, textBox, false)
        }
        
        currentTextBox?.let { textBox ->
            drawTextBox(canvas, textBox, true)
        }
    }
    
    private fun drawConfirmedTextBoxes(canvas: Canvas) {
        for (textBox in confirmedTextBoxes) {
            drawTextBox(canvas, textBox, false)
        }
    }
    
    private fun drawTextBox(canvas: Canvas, textBox: TextBox, isEditing: Boolean) {
        val paint = Paint(textPaint)
        applyFontStyle(paint, textBox.fontStyle)
        paint.textSize = textBox.textSize
        paint.color = textBox.textColor
        
        val textBounds = android.graphics.Rect()
        paint.getTextBounds(textBox.text, 0, textBox.text.length, textBounds)
        
        val padding = 20f
        val textWidth = textBounds.width() + padding * 2
        val textHeight = textBounds.height() + padding * 2
        
        textBox.width = textWidth
        textBox.height = textHeight
        
        val left = textBox.x - textWidth / 2
        val top = textBox.y - textHeight / 2
        val right = left + textWidth
        val bottom = top + textHeight
        
        canvas.drawRect(left, top, right, bottom, textBackgroundPaint)
        
        if (isEditing) {
            canvas.drawRect(left, top, right, bottom, textFramePaint)
            
            val handleRadius = 15f
            val handleColor = 0xFF4CAF50.toInt()
            val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            handlePaint.color = handleColor
            handlePaint.style = Paint.Style.FILL
            
            canvas.drawCircle(left, top, handleRadius, handlePaint)
            canvas.drawCircle(right, top, handleRadius, handlePaint)
            canvas.drawCircle(left, bottom, handleRadius, handlePaint)
            canvas.drawCircle(right, bottom, handleRadius, handlePaint)
        }
        
        val textX = textBox.x - textBounds.exactCenterX()
        val textY = textBox.y - textBounds.exactCenterY()
        canvas.drawText(textBox.text, textX, textY, paint)
    }
    
    private fun applyFontStyle(paint: Paint, fontStyle: Int) {
        when (fontStyle) {
            FONT_STYLE_NORMAL -> {
                paint.typeface = android.graphics.Typeface.DEFAULT
                paint.isFakeBoldText = false
                paint.textSkewX = 0f
            }
            FONT_STYLE_BOLD -> {
                paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
                paint.isFakeBoldText = true
                paint.textSkewX = 0f
            }
            FONT_STYLE_ITALIC -> {
                paint.typeface = android.graphics.Typeface.DEFAULT
                paint.isFakeBoldText = false
                paint.textSkewX = -0.25f
            }
            FONT_STYLE_BOLD_ITALIC -> {
                paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
                paint.isFakeBoldText = true
                paint.textSkewX = -0.25f
            }
            FONT_STYLE_MONOSPACE -> {
                paint.typeface = android.graphics.Typeface.MONOSPACE
                paint.isFakeBoldText = false
                paint.textSkewX = 0f
            }
        }
    }
    
    private fun drawEraserStroke(canvas: Canvas, stroke: EraserStroke) {
        drawEraserPath(canvas, stroke.path, stroke.size)
    }
    
    private fun drawEraserPath(canvas: Canvas, path: Path, size: Float) {
        val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        pathPaint.style = Paint.Style.STROKE
        pathPaint.strokeWidth = size * 2
        pathPaint.strokeCap = Paint.Cap.ROUND
        pathPaint.strokeJoin = Paint.Join.ROUND
        pathPaint.color = 0xFFFFFFFF.toInt()
        
        canvas.drawPath(path, pathPaint)
    }
    
    private fun drawDrawStroke(canvas: Canvas, stroke: DrawStroke) {
        drawDrawPath(canvas, stroke.path, stroke.size, stroke.color)
    }
    
    private fun drawDrawPath(canvas: Canvas, path: Path, size: Float, color: Int) {
        val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        pathPaint.style = Paint.Style.STROKE
        pathPaint.strokeWidth = size
        pathPaint.strokeCap = Paint.Cap.ROUND
        pathPaint.strokeJoin = Paint.Join.ROUND
        pathPaint.color = color
        
        canvas.drawPath(path, pathPaint)
    }
    
    private fun drawPerspectiveHandles(canvas: Canvas) {
        val path = Path()
        path.moveTo(transformedImageCorners[0], transformedImageCorners[1])
        path.lineTo(transformedImageCorners[2], transformedImageCorners[3])
        path.lineTo(transformedImageCorners[6], transformedImageCorners[7])
        path.lineTo(transformedImageCorners[4], transformedImageCorners[5])
        path.close()
        canvas.drawPath(path, perspectiveLinePaint)
        
        for (i in 0 until 4) {
            val x = transformedImageCorners[i * 2]
            val y = transformedImageCorners[i * 2 + 1]
            canvas.drawCircle(x, y, perspectiveHandleRadius, perspectiveHandlePaint)
        }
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

        when (operationMode) {
            OPERATION_MODE_ALL -> {
                return handleAllModeTouch(event)
            }
            OPERATION_MODE_CROP -> {
                return handleCropModeTouch(event)
            }
            OPERATION_MODE_ROTATE -> {
                return handleRotateModeTouch(event)
            }
            OPERATION_MODE_PERSPECTIVE -> {
                return handlePerspectiveModeTouch(event)
            }
            OPERATION_MODE_BRIGHTNESS -> {
                return handleBrightnessModeTouch(event)
            }
            OPERATION_MODE_COLOR -> {
                return handleColorModeTouch(event)
            }
            OPERATION_MODE_ERASER -> {
                return handleEraserModeTouch(event)
            }
            OPERATION_MODE_TEXT -> {
                return handleTextModeTouch(event)
            }
            OPERATION_MODE_DRAW -> {
                return handleDrawModeTouch(event)
            }
            OPERATION_MODE_MAGIC_WAND -> {
                return handleMagicWandModeTouch(event)
            }
            else -> {
                return handleAllModeTouch(event)
            }
        }
    }
    
    private fun handleBrightnessModeTouch(event: MotionEvent): Boolean {
        return false
    }
    
    private fun handleColorModeTouch(event: MotionEvent): Boolean {
        return false
    }
    
    private fun handleEraserModeTouch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val x = event.x
        val y = event.y

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                touchMode = TOUCH_MODE_ERASER
                currentEraserPath = Path()
                currentEraserPoints = mutableListOf()
                currentEraserPath?.moveTo(x, y)
                currentEraserPoints?.add(x)
                currentEraserPoints?.add(y)
                lastEraserX = x
                lastEraserY = y
                invalidate()
            }
            
            MotionEvent.ACTION_MOVE -> {
                if (touchMode == TOUCH_MODE_ERASER) {
                    currentEraserPath?.lineTo(x, y)
                    currentEraserPoints?.add(x)
                    currentEraserPoints?.add(y)
                    lastEraserX = x
                    lastEraserY = y
                    invalidate()
                }
            }
            
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (touchMode == TOUCH_MODE_ERASER) {
                    currentEraserPath?.let { path ->
                        currentEraserPoints?.let { points ->
                            eraserStrokes.add(EraserStroke(path, points, eraserSize))
                        }
                    }
                    currentEraserPath = null
                    currentEraserPoints = null
                }
                resetTouchState()
            }
        }

        return true
    }
    
    private fun handleDrawModeTouch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val x = event.x
        val y = event.y

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                touchMode = TOUCH_MODE_DRAW
                currentDrawPath = Path()
                currentDrawPoints = mutableListOf()
                currentDrawPath?.moveTo(x, y)
                currentDrawPoints?.add(x)
                currentDrawPoints?.add(y)
                lastDrawX = x
                lastDrawY = y
                invalidate()
            }
            
            MotionEvent.ACTION_MOVE -> {
                if (touchMode == TOUCH_MODE_DRAW) {
                    currentDrawPath?.lineTo(x, y)
                    currentDrawPoints?.add(x)
                    currentDrawPoints?.add(y)
                    lastDrawX = x
                    lastDrawY = y
                    invalidate()
                }
            }
            
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (touchMode == TOUCH_MODE_DRAW) {
                    currentDrawPath?.let { path ->
                        currentDrawPoints?.let { points ->
                            drawStrokes.add(DrawStroke(path, points, drawSize, drawColor))
                        }
                    }
                    currentDrawPath = null
                    currentDrawPoints = null
                }
                resetTouchState()
            }
        }

        return true
    }
    
    private fun handleTextModeTouch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val x = event.x
        val y = event.y

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                if (currentTextBox?.let { isPointInTextBox(x, y, it) } == true) {
                    touchMode = TOUCH_MODE_TEXT
                    isDraggingTextBox = true
                    lastTextTouchX = x
                    lastTextTouchY = y
                    invalidate()
                }
            }
            
            MotionEvent.ACTION_MOVE -> {
                if (touchMode == TOUCH_MODE_TEXT && isDraggingTextBox) {
                    currentTextBox?.let { textBox ->
                        val dx = x - lastTextTouchX
                        val dy = y - lastTextTouchY
                        textBox.x += dx
                        textBox.y += dy
                        lastTextTouchX = x
                        lastTextTouchY = y
                        invalidate()
                    }
                }
            }
            
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (touchMode == TOUCH_MODE_TEXT) {
                    isDraggingTextBox = false
                }
                resetTouchState()
            }
        }

        return true
    }
    
    private fun isPointInTextBox(x: Float, y: Float, textBox: TextBox): Boolean {
        val left = textBox.x - textBox.width / 2
        val top = textBox.y - textBox.height / 2
        val right = left + textBox.width
        val bottom = top + textBox.height
        
        return x >= left && x <= right && y >= top && y <= bottom
    }
    
    private fun handleAllModeTouch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val pointerId = event.getPointerId(pointerIndex)

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y

                if (perspectiveMode != PERSPECTIVE_MODE_NONE) {
                    activePerspectiveHandle = getTouchedPerspectiveHandle(x, y)
                    if (activePerspectiveHandle >= 0) {
                        touchMode = TOUCH_MODE_PERSPECTIVE
                        lastTouchX = x
                        lastTouchY = y
                    } else {
                        touchMode = TOUCH_MODE_DRAG
                        isDraggingFrame = false
                        lastTouchX = x
                        lastTouchY = y
                        activePointerId = pointerId
                    }
                } else {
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
                handleMoveEvent(event)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetTouchState()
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
    
    private fun handleCropModeTouch(event: MotionEvent): Boolean {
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
                    if (isPointInCropFrame(x, y)) {
                        touchMode = TOUCH_MODE_DRAG
                        isDraggingFrame = true
                    } else {
                        touchMode = TOUCH_MODE_NONE
                    }
                    
                    lastTouchX = x
                    lastTouchY = y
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
                    TOUCH_MODE_DRAG -> {
                        if (isDraggingFrame) {
                            val dx = event.x - lastTouchX
                            val dy = event.y - lastTouchY
                            moveCropFrame(dx, dy)
                            lastTouchX = event.x
                            lastTouchY = event.y
                            invalidate()
                        }
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetTouchState()
            }

            MotionEvent.ACTION_POINTER_UP -> {
            }
        }

        return true
    }
    
    private fun handleRotateModeTouch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val pointerId = event.getPointerId(pointerIndex)

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y
                touchMode = TOUCH_MODE_DRAG
                isDraggingFrame = false
                lastTouchX = x
                lastTouchY = y
                activePointerId = pointerId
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
                handleMoveEvent(event)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetTouchState()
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
    
    private fun handlePerspectiveModeTouch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val pointerId = event.getPointerId(pointerIndex)

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y
                
                if (perspectiveMode != PERSPECTIVE_MODE_NONE) {
                    activePerspectiveHandle = getTouchedPerspectiveHandle(x, y)
                    if (activePerspectiveHandle >= 0) {
                        touchMode = TOUCH_MODE_PERSPECTIVE
                        lastTouchX = x
                        lastTouchY = y
                    } else {
                        touchMode = TOUCH_MODE_NONE
                    }
                } else {
                    touchMode = TOUCH_MODE_NONE
                }
            }

            MotionEvent.ACTION_MOVE -> {
                when (touchMode) {
                    TOUCH_MODE_PERSPECTIVE -> {
                        val x = event.x
                        val y = event.y
                        handlePerspectiveTransform(x, y)
                        lastTouchX = x
                        lastTouchY = y
                        invalidate()
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetTouchState()
            }

            MotionEvent.ACTION_POINTER_UP -> {
            }
        }

        return true
    }
    
    private fun handleMoveEvent(event: MotionEvent) {
        when (touchMode) {
            TOUCH_MODE_PERSPECTIVE -> {
                val x = event.x
                val y = event.y
                handlePerspectiveTransform(x, y)
                lastTouchX = x
                lastTouchY = y
                invalidate()
            }
            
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
    
    private fun resetTouchState() {
        touchMode = TOUCH_MODE_NONE
        activePointerId = INVALID_POINTER_ID
        activeCorner = -1
        activePerspectiveHandle = -1
        isDraggingFrame = false
    }

    private fun getAngleBetweenPointers(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    private fun getTouchedPerspectiveHandle(x: Float, y: Float): Int {
        for (i in 0 until 4) {
            val cx = transformedImageCorners[i * 2]
            val cy = transformedImageCorners[i * 2 + 1]
            if (Math.hypot((x - cx).toDouble(), (y - cy).toDouble()) <= perspectiveHandleRadius * 2) {
                return i
            }
        }
        return -1
    }
    
    private fun handlePerspectiveTransform(x: Float, y: Float) {
        if (activePerspectiveHandle < 0 || originalBitmap == null) return
        
        val dx = x - lastTouchX
        val dy = y - lastTouchY
        
        when (perspectiveMode) {
            PERSPECTIVE_MODE_FREE -> {
                transformedImageCorners[activePerspectiveHandle * 2] += dx
                transformedImageCorners[activePerspectiveHandle * 2 + 1] += dy
            }
            
            PERSPECTIVE_MODE_HORIZONTAL -> {
                when (activePerspectiveHandle) {
                    0 -> {
                        transformedImageCorners[0] += dx
                        transformedImageCorners[1] += dy
                        transformedImageCorners[4] += dx
                        transformedImageCorners[5] += dy
                    }
                    1 -> {
                        transformedImageCorners[2] += dx
                        transformedImageCorners[3] += dy
                        transformedImageCorners[6] += dx
                        transformedImageCorners[7] += dy
                    }
                    2 -> {
                        transformedImageCorners[0] += dx
                        transformedImageCorners[1] += dy
                        transformedImageCorners[4] += dx
                        transformedImageCorners[5] += dy
                    }
                    3 -> {
                        transformedImageCorners[2] += dx
                        transformedImageCorners[3] += dy
                        transformedImageCorners[6] += dx
                        transformedImageCorners[7] += dy
                    }
                }
            }
            
            PERSPECTIVE_MODE_VERTICAL -> {
                when (activePerspectiveHandle) {
                    0 -> {
                        transformedImageCorners[0] += dx
                        transformedImageCorners[1] += dy
                        transformedImageCorners[2] += dx
                        transformedImageCorners[3] += dy
                    }
                    1 -> {
                        transformedImageCorners[0] += dx
                        transformedImageCorners[1] += dy
                        transformedImageCorners[2] += dx
                        transformedImageCorners[3] += dy
                    }
                    2 -> {
                        transformedImageCorners[4] += dx
                        transformedImageCorners[5] += dy
                        transformedImageCorners[6] += dx
                        transformedImageCorners[7] += dy
                    }
                    3 -> {
                        transformedImageCorners[4] += dx
                        transformedImageCorners[5] += dy
                        transformedImageCorners[6] += dx
                        transformedImageCorners[7] += dy
                    }
                }
            }
            
            PERSPECTIVE_MODE_CENTER -> {
                val centerX = (transformedImageCorners[0] + transformedImageCorners[6]) / 2
                val centerY = (transformedImageCorners[1] + transformedImageCorners[7]) / 2
                
                when (activePerspectiveHandle) {
                    0 -> {
                        val oppositeX = transformedImageCorners[6]
                        val oppositeY = transformedImageCorners[7]
                        transformedImageCorners[0] += dx
                        transformedImageCorners[1] += dy
                        val newCenterX = (transformedImageCorners[0] + oppositeX) / 2
                        val newCenterY = (transformedImageCorners[1] + oppositeY) / 2
                        val adjustX = centerX - newCenterX
                        val adjustY = centerY - newCenterY
                        transformedImageCorners[0] += adjustX
                        transformedImageCorners[1] += adjustY
                        transformedImageCorners[6] += adjustX
                        transformedImageCorners[7] += adjustY
                    }
                    1 -> {
                        val oppositeX = transformedImageCorners[4]
                        val oppositeY = transformedImageCorners[5]
                        transformedImageCorners[2] += dx
                        transformedImageCorners[3] += dy
                        val newCenterX = (transformedImageCorners[2] + oppositeX) / 2
                        val newCenterY = (transformedImageCorners[3] + oppositeY) / 2
                        val adjustX = centerX - newCenterX
                        val adjustY = centerY - newCenterY
                        transformedImageCorners[2] += adjustX
                        transformedImageCorners[3] += adjustY
                        transformedImageCorners[4] += adjustX
                        transformedImageCorners[5] += adjustY
                    }
                    2 -> {
                        val oppositeX = transformedImageCorners[2]
                        val oppositeY = transformedImageCorners[3]
                        transformedImageCorners[4] += dx
                        transformedImageCorners[5] += dy
                        val newCenterX = (transformedImageCorners[4] + oppositeX) / 2
                        val newCenterY = (transformedImageCorners[5] + oppositeY) / 2
                        val adjustX = centerX - newCenterX
                        val adjustY = centerY - newCenterY
                        transformedImageCorners[4] += adjustX
                        transformedImageCorners[5] += adjustY
                        transformedImageCorners[2] += adjustX
                        transformedImageCorners[3] += adjustY
                    }
                    3 -> {
                        val oppositeX = transformedImageCorners[0]
                        val oppositeY = transformedImageCorners[1]
                        transformedImageCorners[6] += dx
                        transformedImageCorners[7] += dy
                        val newCenterX = (transformedImageCorners[6] + oppositeX) / 2
                        val newCenterY = (transformedImageCorners[7] + oppositeY) / 2
                        val adjustX = centerX - newCenterX
                        val adjustY = centerY - newCenterY
                        transformedImageCorners[6] += adjustX
                        transformedImageCorners[7] += adjustY
                        transformedImageCorners[0] += adjustX
                        transformedImageCorners[1] += adjustY
                    }
                }
            }
        }
        
        updatePerspectiveMatrix()
    }
    
    private fun updatePerspectiveMatrix() {
        originalBitmap?.let { bitmap ->
            val displayCorners = FloatArray(8)
            displayMatrix.mapPoints(displayCorners, originalImageCorners)
            
            perspectiveMatrix.reset()
            val success = perspectiveMatrix.setPolyToPoly(
                displayCorners, 0,
                transformedImageCorners, 0,
                4
            )
            
            if (success) {
                perspectiveMatrix.invert(inversePerspectiveMatrix)
            }
        }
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
            if (perspectiveMode != PERSPECTIVE_MODE_NONE) {
                return getPerspectiveCorrectedBitmap()
            }
            
            if (rotationDegrees == 0f) {
                return internalGetCroppedBitmap()
            }

            val savedCropFrameRect = RectF(cropFrameRect)
            val savedScaleFactor = scaleFactor
            val savedTranslateX = translateX
            val savedTranslateY = translateY
            val savedRotation = rotationDegrees
            val savedMinScale = minScale
            val savedMaxScale = maxScale
            val savedAspectRatioX = aspectRatioX
            val savedAspectRatioY = aspectRatioY
            val savedIsFixedAspectRatio = isFixedAspectRatio

            try {
                val rotatedBitmap = getRotatedBitmap(bitmap) ?: return null
                
                originalBitmap = rotatedBitmap
                rotationDegrees = 0f
                
                val viewWidth = width.toFloat()
                val viewHeight = height.toFloat()
                val bitmapWidth = rotatedBitmap.width.toFloat()
                val bitmapHeight = rotatedBitmap.height.toFloat()
                
                if (viewWidth > 0 && viewHeight > 0 && bitmapWidth > 0 && bitmapHeight > 0) {
                    val scaleX = viewWidth / bitmapWidth
                    val scaleY = viewHeight / bitmapHeight
                    scaleFactor = min(scaleX, scaleY)
                    minScale = scaleFactor
                    maxScale = scaleFactor * 10
                    translateX = viewWidth / 2
                    translateY = viewHeight / 2
                }
                
                aspectRatioX = 1
                aspectRatioY = 1
                isFixedAspectRatio = false
                
                updateMatrix()
                updateCropFrame()
                
                val cropMatrix = Matrix()
                val targetWidth = savedCropFrameRect.width()
                val targetHeight = savedCropFrameRect.height()
                val targetCenterX = savedCropFrameRect.centerX()
                val targetCenterY = savedCropFrameRect.centerY()
                
                val currentWidth = cropFrameRect.width()
                val currentHeight = cropFrameRect.height()
                val currentCenterX = cropFrameRect.centerX()
                val currentCenterY = cropFrameRect.centerY()
                
                val scaleW = targetWidth / currentWidth
                val scaleH = targetHeight / currentHeight
                val scaleCrop = min(scaleW, scaleH)
                
                val newWidth = currentWidth * scaleCrop
                val newHeight = currentHeight * scaleCrop
                
                cropFrameRect.left = targetCenterX - newWidth / 2
                cropFrameRect.top = targetCenterY - newHeight / 2
                cropFrameRect.right = targetCenterX + newWidth / 2
                cropFrameRect.bottom = targetCenterY + newHeight / 2
                
                val margin = 40f
                cropFrameRect.left = max(margin, cropFrameRect.left)
                cropFrameRect.top = max(margin, cropFrameRect.top)
                cropFrameRect.right = min(viewWidth - margin, cropFrameRect.right)
                cropFrameRect.bottom = min(viewHeight - margin, cropFrameRect.bottom)
                
                updateCorners()
                
                val result = internalGetCroppedBitmap()
                return result
            } finally {
                originalBitmap = bitmap
                cropFrameRect.set(savedCropFrameRect)
                scaleFactor = savedScaleFactor
                translateX = savedTranslateX
                translateY = savedTranslateY
                rotationDegrees = savedRotation
                minScale = savedMinScale
                maxScale = savedMaxScale
                aspectRatioX = savedAspectRatioX
                aspectRatioY = savedAspectRatioY
                isFixedAspectRatio = savedIsFixedAspectRatio
                updateMatrix()
                updateCorners()
            }
        }
        return null
    }
    
    private fun getPerspectiveCorrectedBitmap(): Bitmap? {
        originalBitmap?.let { bitmap ->
            try {
                val bitmapWidth = bitmap.width.toFloat()
                val bitmapHeight = bitmap.height.toFloat()
                
                val srcCorners = floatArrayOf(
                    0f, 0f,
                    bitmapWidth, 0f,
                    0f, bitmapHeight,
                    bitmapWidth, bitmapHeight
                )
                
                val displayCorners = FloatArray(8)
                displayMatrix.mapPoints(displayCorners, srcCorners)
                
                val perspectiveTransform = Matrix()
                val success = perspectiveTransform.setPolyToPoly(
                    displayCorners, 0,
                    transformedImageCorners, 0,
                    4
                )
                
                if (!success) {
                    return bitmap
                }
                
                val inverseDisplayMatrix = Matrix()
                displayMatrix.invert(inverseDisplayMatrix)
                
                val finalMatrix = Matrix()
                finalMatrix.set(inverseDisplayMatrix)
                finalMatrix.postConcat(perspectiveTransform)
                finalMatrix.postConcat(displayMatrix)
                
                val resultBitmap = Bitmap.createBitmap(
                    bitmap.width,
                    bitmap.height,
                    Bitmap.Config.ARGB_8888
                )
                
                val canvas = Canvas(resultBitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.isFilterBitmap = true
                paint.isDither = true
                
                canvas.drawBitmap(bitmap, finalMatrix, paint)
                
                return resultBitmap
            } catch (e: Exception) {
                e.printStackTrace()
                return bitmap
            }
        }
        return null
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
                val cropped = Bitmap.createBitmap(bitmap, left, top, width, height)
                return applyBrightnessToBitmap(cropped)
            }
        }
        return null
    }
    
    private fun applyBrightnessToBitmap(bitmap: Bitmap): Bitmap {
        if (brightness == 0f) {
            return bitmap
        }
        
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        
        val adjustedBrightness = brightness / 100f * 255f
        val colorMatrix = ColorMatrix(floatArrayOf(
            1f, 0f, 0f, 0f, adjustedBrightness,
            0f, 1f, 0f, 0f, adjustedBrightness,
            0f, 0f, 1f, 0f, adjustedBrightness,
            0f, 0f, 0f, 1f, 0f
        ))
        
        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        
        return result
    }
    
    fun getBitmapWithBrightness(): Bitmap? {
        originalBitmap?.let { bitmap ->
            if (brightness == 0f) {
                return bitmap
            }
            return applyBrightnessToBitmap(bitmap)
        }
        return null
    }
    
    fun getBitmapWithColorAdjustments(): Bitmap? {
        originalBitmap?.let { bitmap ->
            if (saturation == 0f && warmth == 0f && grayscale == 0f) {
                return bitmap
            }
            return applyColorAdjustmentsToBitmap(bitmap)
        }
        return null
    }
    
    private fun applyColorAdjustmentsToBitmap(bitmap: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        
        paint.colorFilter = ColorMatrixColorFilter(colorAdjustmentMatrix)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        
        return result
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
    
    fun setFilter(filterType: Int) {
        currentFilter = filterType
        previewFilterBitmap?.recycle()
        previewFilterBitmap = null
        
        originalBitmap?.let { bitmap ->
            when (filterType) {
                FILTER_GAUSSIAN_BLUR -> {
                    previewFilterBitmap = applyGaussianBlur(bitmap)
                }
                FILTER_VINTAGE -> {
                    updateVintageMatrix()
                }
                FILTER_FISHEYE -> {
                    previewFilterBitmap = applyFisheye(bitmap)
                }
            }
        }
        invalidate()
    }
    
    fun setFilterWithPreview(filterType: Int, previewBitmap: Bitmap?) {
        currentFilter = filterType
        previewFilterBitmap?.recycle()
        previewFilterBitmap = previewBitmap
        
        if (filterType == FILTER_VINTAGE) {
            updateVintageMatrix()
        }
        
        invalidate()
    }
    
    fun getOriginalBitmap(): Bitmap? {
        return originalBitmap
    }
    
    fun getCurrentFilter(): Int {
        return currentFilter
    }
    
    fun resetFilter() {
        currentFilter = FILTER_NONE
        previewFilterBitmap?.recycle()
        previewFilterBitmap = null
        vintageMatrix.reset()
        invalidate()
    }
    
    private fun updateVintageMatrix() {
        vintageMatrix.reset()
        vintageMatrix.set(floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
    }
    
    private fun applyGaussianBlur(bitmap: Bitmap): Bitmap {
        val maxSize = 800
        val scaleRatio = minOf(maxSize.toFloat() / bitmap.width, maxSize.toFloat() / bitmap.height)
        
        val scaledBitmap = if (scaleRatio < 1f) {
            val matrix = Matrix()
            matrix.postScale(scaleRatio, scaleRatio)
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
        
        val radius = 8
        val width = scaledBitmap.width
        val height = scaledBitmap.height
        
        val pixels = IntArray(width * height)
        scaledBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        
        val tempPixels = IntArray(width * height)
        val resultPixels = IntArray(width * height)
        
        boxBlurHorizontal(pixels, tempPixels, width, height, radius)
        boxBlurVertical(tempPixels, resultPixels, width, height, radius)
        
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(resultPixels, 0, width, 0, 0, width, height)
        
        if (scaleRatio < 1f && scaledBitmap != bitmap) {
            scaledBitmap.recycle()
            val scaleBackMatrix = Matrix()
            scaleBackMatrix.postScale(bitmap.width.toFloat() / width, bitmap.height.toFloat() / height)
            val finalResult = Bitmap.createBitmap(result, 0, 0, width, height, scaleBackMatrix, true)
            result.recycle()
            return finalResult
        }
        
        return result
    }
    
    private fun boxBlurHorizontal(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int) {
        val tableSize = 2 * radius + 1
        
        for (y in 0 until height) {
            var r = 0
            var g = 0
            var b = 0
            var a = 0
            
            for (x in -radius..radius) {
                val clampedX = x.coerceIn(0, width - 1)
                val pixel = source[y * width + clampedX]
                r += (pixel shr 16) and 0xFF
                g += (pixel shr 8) and 0xFF
                b += pixel and 0xFF
                a += (pixel shr 24) and 0xFF
            }
            
            for (x in 0 until width) {
                target[y * width + x] = (a / tableSize shl 24) or 
                                          (r / tableSize shl 16) or 
                                          (g / tableSize shl 8) or 
                                          (b / tableSize)
                
                val removeX = (x - radius).coerceIn(0, width - 1)
                val addX = (x + radius + 1).coerceIn(0, width - 1)
                
                val removePixel = source[y * width + removeX]
                val addPixel = source[y * width + addX]
                
                r -= (removePixel shr 16) and 0xFF
                g -= (removePixel shr 8) and 0xFF
                b -= removePixel and 0xFF
                a -= (removePixel shr 24) and 0xFF
                
                r += (addPixel shr 16) and 0xFF
                g += (addPixel shr 8) and 0xFF
                b += addPixel and 0xFF
                a += (addPixel shr 24) and 0xFF
            }
        }
    }
    
    private fun boxBlurVertical(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int) {
        val tableSize = 2 * radius + 1
        
        for (x in 0 until width) {
            var r = 0
            var g = 0
            var b = 0
            var a = 0
            
            for (y in -radius..radius) {
                val clampedY = y.coerceIn(0, height - 1)
                val pixel = source[clampedY * width + x]
                r += (pixel shr 16) and 0xFF
                g += (pixel shr 8) and 0xFF
                b += pixel and 0xFF
                a += (pixel shr 24) and 0xFF
            }
            
            for (y in 0 until height) {
                target[y * width + x] = (a / tableSize shl 24) or 
                                          (r / tableSize shl 16) or 
                                          (g / tableSize shl 8) or 
                                          (b / tableSize)
                
                val removeY = (y - radius).coerceIn(0, height - 1)
                val addY = (y + radius + 1).coerceIn(0, height - 1)
                
                val removePixel = source[removeY * width + x]
                val addPixel = source[addY * width + x]
                
                r -= (removePixel shr 16) and 0xFF
                g -= (removePixel shr 8) and 0xFF
                b -= removePixel and 0xFF
                a -= (removePixel shr 24) and 0xFF
                
                r += (addPixel shr 16) and 0xFF
                g += (addPixel shr 8) and 0xFF
                b += addPixel and 0xFF
                a += (addPixel shr 24) and 0xFF
            }
        }
    }
    
    private fun applyFisheye(bitmap: Bitmap): Bitmap {
        val maxSize = 800
        val scaleRatio = minOf(maxSize.toFloat() / bitmap.width, maxSize.toFloat() / bitmap.height)
        
        val scaledBitmap = if (scaleRatio < 1f) {
            val matrix = Matrix()
            matrix.postScale(scaleRatio, scaleRatio)
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
        
        val width = scaledBitmap.width
        val height = scaledBitmap.height
        val centerX = width / 2f
        val centerY = height / 2f
        val maxRadius = minOf(centerX, centerY)
        val strength = 1.5f
        
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        scaledBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        
        val resultPixels = IntArray(width * height)
        
        for (y in 0 until height) {
            for (x in 0 until width) {
                val dx = x - centerX
                val dy = y - centerY
                val distance = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                
                if (distance < maxRadius) {
                    val normalizedDist = distance / maxRadius
                    val newDist = normalizedDist * normalizedDist * strength * maxRadius
                    
                    val ratio = if (distance > 0) newDist / distance else 0f
                    val srcX = (centerX + dx * ratio).toInt()
                    val srcY = (centerY + dy * ratio).toInt()
                    
                    val clampedSrcX = srcX.coerceIn(0, width - 1)
                    val clampedSrcY = srcY.coerceIn(0, height - 1)
                    
                    resultPixels[y * width + x] = pixels[clampedSrcY * width + clampedSrcX]
                } else {
                    resultPixels[y * width + x] = 0xFF000000.toInt()
                }
            }
        }
        
        result.setPixels(resultPixels, 0, width, 0, 0, width, height)
        
        if (scaleRatio < 1f && scaledBitmap != bitmap) {
            scaledBitmap.recycle()
            val scaleBackMatrix = Matrix()
            scaleBackMatrix.postScale(bitmap.width.toFloat() / width, bitmap.height.toFloat() / height)
            val finalResult = Bitmap.createBitmap(result, 0, 0, width, height, scaleBackMatrix, true)
            result.recycle()
            return finalResult
        }
        
        return result
    }
    
    fun getBitmapWithFilter(): Bitmap? {
        originalBitmap?.let { bitmap ->
            if (currentFilter == FILTER_NONE) {
                return bitmap
            }
            return applyFilterToBitmap(bitmap)
        }
        return null
    }
    
    private fun applyFilterToBitmap(bitmap: Bitmap): Bitmap {
        return when (currentFilter) {
            FILTER_GAUSSIAN_BLUR -> {
                applyGaussianBlur(bitmap)
            }
            FILTER_VINTAGE -> {
                val result = Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: Bitmap.Config.ARGB_8888)
                val canvas = Canvas(result)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.colorFilter = ColorMatrixColorFilter(vintageMatrix)
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                result
            }
            FILTER_FISHEYE -> {
                applyFisheye(bitmap)
            }
            else -> {
                bitmap
            }
        }
    }
    
    fun setMagicWandTolerance(tolerance: Float) {
        magicWandTolerance = tolerance.coerceIn(MIN_TOLERANCE, MAX_TOLERANCE)
    }
    
    fun getMagicWandTolerance(): Float {
        return magicWandTolerance
    }
    
    fun resetMagicWand() {
        magicWandTolerance = DEFAULT_TOLERANCE
        magicWandSelection = null
        magicWandScaledSelection = null
        magicWandScaleRatio = 1.0f
        magicWandPreviewBitmap?.recycle()
        magicWandPreviewBitmap = null
        magicWandScaledBitmap?.recycle()
        magicWandScaledBitmap = null
        invalidate()
    }
    
    fun resetMagicWandSelection() {
        magicWandSelection = null
        magicWandScaledSelection = null
        magicWandPreviewBitmap?.recycle()
        magicWandPreviewBitmap = null
        invalidate()
    }
    
    private fun updateMagicWandPreviewFromScaled() {
        originalBitmap?.let { bitmap ->
            magicWandPreviewBitmap?.recycle()
            magicWandPreviewBitmap = null
            
            magicWandScaledSelection?.let { scaledSelection ->
                val scaledWidth = magicWandScaledBitmap?.width ?: return@let
                val scaledHeight = magicWandScaledBitmap?.height ?: return@let
                val scaleRatio = magicWandScaleRatio
                
                val previewBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                
                for (y in 0 until bitmap.height) {
                    for (x in 0 until bitmap.width) {
                        val scaledX = (x / scaleRatio).toInt().coerceIn(0, scaledWidth - 1)
                        val scaledY = (y / scaleRatio).toInt().coerceIn(0, scaledHeight - 1)
                        val scaledIndex = scaledY * scaledWidth + scaledX
                        
                        if (scaledSelection[scaledIndex]) {
                            pixels[y * bitmap.width + x] = 0x00000000
                        }
                    }
                }
                
                previewBitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                magicWandPreviewBitmap = previewBitmap
            }
        }
    }
    
    fun getBitmapWithMagicWand(): Bitmap? {
        originalBitmap?.let { bitmap ->
            magicWandScaledSelection?.let { scaledSelection ->
                val scaledWidth = magicWandScaledBitmap?.width ?: return bitmap
                val scaledHeight = magicWandScaledBitmap?.height ?: return bitmap
                val scaleRatio = magicWandScaleRatio
                
                val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                
                for (y in 0 until bitmap.height) {
                    for (x in 0 until bitmap.width) {
                        val scaledX = (x / scaleRatio).toInt().coerceIn(0, scaledWidth - 1)
                        val scaledY = (y / scaleRatio).toInt().coerceIn(0, scaledHeight - 1)
                        val scaledIndex = scaledY * scaledWidth + scaledX
                        
                        if (scaledSelection[scaledIndex]) {
                            pixels[y * bitmap.width + x] = 0x00000000
                        }
                    }
                }
                
                result.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                return result
            }
            
            return bitmap
        }
        return null
    }
    
    private fun prepareScaledBitmap(bitmap: Bitmap): Bitmap {
        magicWandScaledBitmap?.let { 
            if (it.width == bitmap.width && it.height == bitmap.height) {
                return it
            }
            it.recycle()
        }
        
        val maxSize = MAGIC_WAND_MAX_SIZE
        val scaleRatio = minOf(
            maxSize.toFloat() / bitmap.width,
            maxSize.toFloat() / bitmap.height
        )
        
        magicWandScaleRatio = if (scaleRatio < 1f) scaleRatio else 1f
        
        val scaledBitmap = if (scaleRatio < 1f) {
            val matrix = Matrix()
            matrix.postScale(scaleRatio, scaleRatio)
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else {
            bitmap
        }
        
        magicWandScaledBitmap = scaledBitmap
        return scaledBitmap
    }
    
    private fun performMagicWandSelection(bitmapX: Int, bitmapY: Int) {
        originalBitmap?.let { bitmap ->
            val scaledBitmap = prepareScaledBitmap(bitmap)
            val scaledX = (bitmapX * magicWandScaleRatio).toInt()
            val scaledY = (bitmapY * magicWandScaleRatio).toInt()
            
            val width = scaledBitmap.width
            val height = scaledBitmap.height
            
            if (scaledX < 0 || scaledX >= width || scaledY < 0 || scaledY >= height) {
                return
            }
            
            val pixels = IntArray(width * height)
            scaledBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            
            val targetPixel = pixels[scaledY * width + scaledX]
            val targetR = (targetPixel shr 16) and 0xFF
            val targetG = (targetPixel shr 8) and 0xFF
            val targetB = targetPixel and 0xFF
            
            val selection = BooleanArray(width * height)
            val toleranceSquared = (magicWandTolerance * 2.55f * magicWandTolerance * 2.55f).toInt()
            
            val queue = java.util.ArrayDeque<Int>(MAGIC_WAND_QUEUE_INITIAL_CAPACITY)
            val startIndex = scaledY * width + scaledX
            queue.add(startIndex)
            selection[startIndex] = true
            
            while (queue.isNotEmpty()) {
                val index = queue.removeFirst()
                val x = index % width
                val y = index / width
                
                if (x > 0) {
                    val leftIndex = index - 1
                    if (!selection[leftIndex]) {
                        val pixel = pixels[leftIndex]
                        val r = (pixel shr 16) and 0xFF
                        val g = (pixel shr 8) and 0xFF
                        val b = pixel and 0xFF
                        
                        val dr = r - targetR
                        val dg = g - targetG
                        val db = b - targetB
                        
                        if (dr * dr + dg * dg + db * db <= toleranceSquared) {
                            selection[leftIndex] = true
                            queue.add(leftIndex)
                        }
                    }
                }
                
                if (x < width - 1) {
                    val rightIndex = index + 1
                    if (!selection[rightIndex]) {
                        val pixel = pixels[rightIndex]
                        val r = (pixel shr 16) and 0xFF
                        val g = (pixel shr 8) and 0xFF
                        val b = pixel and 0xFF
                        
                        val dr = r - targetR
                        val dg = g - targetG
                        val db = b - targetB
                        
                        if (dr * dr + dg * dg + db * db <= toleranceSquared) {
                            selection[rightIndex] = true
                            queue.add(rightIndex)
                        }
                    }
                }
                
                if (y > 0) {
                    val topIndex = index - width
                    if (!selection[topIndex]) {
                        val pixel = pixels[topIndex]
                        val r = (pixel shr 16) and 0xFF
                        val g = (pixel shr 8) and 0xFF
                        val b = pixel and 0xFF
                        
                        val dr = r - targetR
                        val dg = g - targetG
                        val db = b - targetB
                        
                        if (dr * dr + dg * dg + db * db <= toleranceSquared) {
                            selection[topIndex] = true
                            queue.add(topIndex)
                        }
                    }
                }
                
                if (y < height - 1) {
                    val bottomIndex = index + width
                    if (!selection[bottomIndex]) {
                        val pixel = pixels[bottomIndex]
                        val r = (pixel shr 16) and 0xFF
                        val g = (pixel shr 8) and 0xFF
                        val b = pixel and 0xFF
                        
                        val dr = r - targetR
                        val dg = g - targetG
                        val db = b - targetB
                        
                        if (dr * dr + dg * dg + db * db <= toleranceSquared) {
                            selection[bottomIndex] = true
                            queue.add(bottomIndex)
                        }
                    }
                }
            }
            
            magicWandScaledSelection = selection
            updateMagicWandPreviewFromScaled()
            invalidate()
        }
    }
    
    private fun handleMagicWandModeTouch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val x = event.x
        val y = event.y
        
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val transformedPoints = floatArrayOf(x, y)
                inverseMatrix.mapPoints(transformedPoints)
                
                val bitmapX = transformedPoints[0].toInt()
                val bitmapY = transformedPoints[1].toInt()
                
                originalBitmap?.let { bitmap ->
                    if (bitmapX >= 0 && bitmapX < bitmap.width && bitmapY >= 0 && bitmapY < bitmap.height) {
                        performMagicWandSelection(bitmapX, bitmapY)
                    }
                }
                
                touchMode = TOUCH_MODE_MAGIC_WAND
                return true
            }
            
            MotionEvent.ACTION_MOVE -> {
                if (touchMode == TOUCH_MODE_MAGIC_WAND) {
                    val transformedPoints = floatArrayOf(x, y)
                    inverseMatrix.mapPoints(transformedPoints)
                    
                    val bitmapX = transformedPoints[0].toInt()
                    val bitmapY = transformedPoints[1].toInt()
                    
                    originalBitmap?.let { bitmap ->
                        if (bitmapX >= 0 && bitmapX < bitmap.width && bitmapY >= 0 && bitmapY < bitmap.height) {
                            performMagicWandSelection(bitmapX, bitmapY)
                        }
                    }
                }
                return true
            }
            
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetTouchState()
                return true
            }
        }
        
        return false
    }
}
