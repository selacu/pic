package com.example.helloandroid

import android.Manifest
import android.app.ProgressDialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ListPopupWindow
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.example.helloandroid.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var currentPhotoPath: String = ""
    private var currentBitmap: Bitmap? = null
    private var croppedBitmap: Bitmap? = null
    
    private var currentMode = MODE_NONE
    private var activeSubOptionButton: View? = null
    private var currentColorSubMode = COLOR_SUB_MODE_NONE
    
    private var currentFontIndex = 0
    private var currentTextSize = DEFAULT_TEXT_SIZE
    
    private var isFilterProcessing = false
    
    private var currentTolerance = DEFAULT_TOLERANCE
    
    companion object {
        private const val MODE_NONE = 0
        private const val MODE_CROP = 1
        private const val MODE_ROTATE = 2
        private const val MODE_BRIGHTNESS = 3
        private const val MODE_PERSPECTIVE = 4
        private const val MODE_COLOR = 5
        private const val MODE_ERASER = 6
        private const val MODE_TEXT = 7
        private const val MODE_FILTER = 8
        private const val MODE_DRAW = 9
        private const val MODE_MAGIC_WAND = 10
        
        private const val DEFAULT_TOLERANCE = 30
        
        private const val COLOR_SUB_MODE_NONE = 0
        private const val COLOR_SUB_MODE_SATURATION = 1
        private const val COLOR_SUB_MODE_WARMTH = 2
        private const val COLOR_SUB_MODE_GRAYSCALE = 3
        
        private val FONTS = arrayOf(
            "默认",
            "粗体",
            "斜体",
            "粗斜体",
            "等宽"
        )
        
        private const val DEFAULT_TEXT_SIZE = 30
        private const val DEFAULT_TEXT = "请输入文字"
    }

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val allGranted = permissions.all { it.value }
            if (allGranted) {
                // 权限已授予，可以执行相应操作
            } else {
                Toast.makeText(this, "需要相机和存储权限才能使用此功能", Toast.LENGTH_SHORT).show()
            }
        }

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let {
                loadImage(it)
            }
        }

    private val cameraLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success: Boolean ->
            if (success) {
                val photoFile = File(currentPhotoPath)
                if (photoFile.exists()) {
                    val imageUri = Uri.fromFile(photoFile)
                    loadImage(imageUri)
                }
            } else {
                Toast.makeText(this, "拍照失败", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        checkAndRequestPermissions()
        setupClickListeners()
        showPlaceholderMode()
    }

    private fun setupClickListeners() {
        binding.btnGallery.setOnClickListener {
            openGallery()
        }

        binding.btnCamera.setOnClickListener {
            openCamera()
        }
        
        binding.btnCrop.setOnClickListener {
            switchMode(MODE_CROP)
        }
        
        binding.btnRotate.setOnClickListener {
            switchMode(MODE_ROTATE)
        }
        
        binding.btnBrightness.setOnClickListener {
            switchMode(MODE_BRIGHTNESS)
        }
        
        binding.btnColor.setOnClickListener {
            switchMode(MODE_COLOR)
        }
        
        binding.btnEraser.setOnClickListener {
            switchMode(MODE_ERASER)
        }
        
        binding.btnPerspective.setOnClickListener {
            switchMode(MODE_PERSPECTIVE)
        }
        
        binding.btnText.setOnClickListener {
            switchMode(MODE_TEXT)
        }
        
        binding.btnFilter.setOnClickListener {
            switchMode(MODE_FILTER)
        }
        
        binding.btnDraw.setOnClickListener {
            switchMode(MODE_DRAW)
        }
        
        binding.btnMagicWand.setOnClickListener {
            switchMode(MODE_MAGIC_WAND)
        }
        
        binding.btnFilterGaussianBlur.setOnClickListener {
            applyFilterAsync(CropImageView.FILTER_GAUSSIAN_BLUR, "高斯模糊")
        }
        
        binding.btnFilterVintage.setOnClickListener {
            if (isFilterProcessing) return@setOnClickListener
            
            binding.cropImageView.setFilter(CropImageView.FILTER_VINTAGE)
            resetFilterButtonStyles()
            binding.btnFilterVintage.isSelected = true
            Toast.makeText(this, "已应用复古效果", Toast.LENGTH_SHORT).show()
        }
        
        binding.btnFilterFisheye.setOnClickListener {
            applyFilterAsync(CropImageView.FILTER_FISHEYE, "鱼眼效果")
        }
        
        binding.btnFilterCancel.setOnClickListener {
            binding.cropImageView.resetFilter()
            resetToCropMode()
        }
        
        binding.btnFilterConfirm.setOnClickListener {
            confirmCrop()
        }
        
        binding.btnCancel.setOnClickListener {
            resetToCropMode()
        }
        
        binding.btnConfirm.setOnClickListener {
            confirmCrop()
        }
        
        binding.fabConfirm.setOnClickListener {
            confirmCrop()
        }
        
        binding.btnSubOption1.setOnClickListener {
            handleSubOptionClick(1)
        }
        
        binding.btnSubOption2.setOnClickListener {
            handleSubOptionClick(2)
        }
        
        binding.btnSubOption3.setOnClickListener {
            handleSubOptionClick(3)
        }
        
        binding.btnSubOption4.setOnClickListener {
            handleSubOptionClick(4)
        }
        
        binding.btnSubOption5.setOnClickListener {
            handleSubOptionClick(5)
        }
        
        binding.btnSave.setOnClickListener {
            saveCurrentImage()
        }
        
        binding.seekBarBrightness.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val brightness = (progress - 100).toFloat()
                binding.cropImageView.setBrightness(brightness)
                binding.tvBrightnessValue.text = brightness.toInt().toString()
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.btnResetBrightness.setOnClickListener {
            binding.cropImageView.resetBrightness()
            binding.seekBarBrightness.progress = 100
            binding.tvBrightnessValue.text = "0"
            Toast.makeText(this, "亮度已重置", Toast.LENGTH_SHORT).show()
        }
        
        binding.seekBarSaturation.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val saturation = (progress - 100).toFloat()
                binding.cropImageView.setSaturation(saturation)
                binding.tvSaturationValue.text = saturation.toInt().toString()
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.btnResetSaturation.setOnClickListener {
            binding.cropImageView.resetSaturation()
            binding.seekBarSaturation.progress = 100
            binding.tvSaturationValue.text = "0"
            Toast.makeText(this, "饱和度已重置", Toast.LENGTH_SHORT).show()
        }
        
        binding.seekBarWarmth.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val warmth = (progress - 100).toFloat()
                binding.cropImageView.setWarmth(warmth)
                binding.tvWarmthValue.text = warmth.toInt().toString()
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.btnResetWarmth.setOnClickListener {
            binding.cropImageView.resetWarmth()
            binding.seekBarWarmth.progress = 100
            binding.tvWarmthValue.text = "0"
            Toast.makeText(this, "色温已重置", Toast.LENGTH_SHORT).show()
        }
        
        binding.seekBarGrayscale.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val grayscale = progress.toFloat()
                binding.cropImageView.setGrayscale(grayscale)
                binding.tvGrayscaleValue.text = grayscale.toInt().toString()
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.btnResetGrayscale.setOnClickListener {
            binding.cropImageView.resetGrayscale()
            binding.seekBarGrayscale.progress = 0
            binding.tvGrayscaleValue.text = "0"
            Toast.makeText(this, "灰色已重置", Toast.LENGTH_SHORT).show()
        }
        
        binding.seekBarEraserSize.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val eraserSize = progress.toFloat()
                binding.cropImageView.setEraserSize(eraserSize)
                binding.tvEraserSizeValue.text = eraserSize.toInt().toString()
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.btnResetEraserSize.setOnClickListener {
            binding.cropImageView.resetEraserSize()
            binding.seekBarEraserSize.progress = 20
            binding.tvEraserSizeValue.text = "20"
            Toast.makeText(this, "笔触大小已重置", Toast.LENGTH_SHORT).show()
        }
        
        binding.btnFontSelect.setOnClickListener {
            showFontSelector()
        }
        
        binding.seekBarTextSize.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                currentTextSize = if (progress < 10) 10 else progress
                binding.tvTextSizeValue.text = currentTextSize.toString()
                binding.cropImageView.setTextSize(currentTextSize.toFloat())
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.btnTextCancel.setOnClickListener {
            binding.cropImageView.cancelTextEdit()
            resetToCropMode()
        }
        
        binding.btnTextConfirm.setOnClickListener {
            val text = binding.etTextInput.text.toString().trim()
            if (text.isNotEmpty()) {
                binding.cropImageView.setTextContent(text)
            }
            binding.cropImageView.confirmTextEdit()
            resetToCropMode()
        }
        
        binding.seekBarDrawSize.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                val drawSize = if (progress < 5) 5 else progress
                binding.tvDrawSizeValue.text = drawSize.toString()
                binding.cropImageView.setDrawSize(drawSize.toFloat())
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.seekBarTolerance.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                currentTolerance = if (progress < 5) 5 else progress
                binding.tvToleranceValue.text = currentTolerance.toString()
                binding.cropImageView.setMagicWandTolerance(currentTolerance.toFloat())
            }
            
            override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
            
            override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
        })
        
        binding.btnMagicWandReset.setOnClickListener {
            binding.cropImageView.resetMagicWandSelection()
            Toast.makeText(this, "已重置选择", Toast.LENGTH_SHORT).show()
        }
        
        binding.btnMagicWandCancel.setOnClickListener {
            binding.cropImageView.resetMagicWand()
            resetToCropMode()
        }
        
        binding.btnMagicWandConfirm.setOnClickListener {
            confirmCrop()
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(Manifest.permission.CAMERA)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }

        if (permissions.isNotEmpty()) {
            requestPermissionLauncher.launch(permissions.toTypedArray())
        }
    }

    private fun openGallery() {
        galleryLauncher.launch("image/*")
    }

    private fun openCamera() {
        try {
            val photoFile = createImageFile()
            val photoURI: Uri = FileProvider.getUriForFile(
                this,
                "com.example.helloandroid.fileprovider",
                photoFile
            )
            currentPhotoPath = photoFile.absolutePath
            cameraLauncher.launch(photoURI)
        } catch (ex: IOException) {
            Toast.makeText(this, "创建图片文件失败: ${ex.message}", Toast.LENGTH_SHORT).show()
        }
    }

    @Throws(IOException::class)
    private fun createImageFile(): File {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir: File? = getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        return File.createTempFile(
            "JPEG_${timeStamp}_",
            ".jpg",
            storageDir
        ).apply {
            currentPhotoPath = absolutePath
        }
    }

    private fun loadImage(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val bitmap: Bitmap? = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()

            bitmap?.let {
                currentBitmap = it
                binding.cropImageView.setImageBitmap(it)
                showCropMode()
                Toast.makeText(this, "图片加载成功", Toast.LENGTH_SHORT).show()
            } ?: run {
                Toast.makeText(this, "图片加载失败", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "图片加载失败: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }
    
    private fun switchMode(newMode: Int) {
        currentMode = newMode
        activeSubOptionButton = null
        
        resetSubOptionButtonStyles()
        hideAllSubPanels()
        
        when (newMode) {
            MODE_CROP -> {
                showCropSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_CROP)
            }
            MODE_ROTATE -> {
                showRotateSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_ROTATE)
            }
            MODE_BRIGHTNESS -> {
                showBrightnessSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_BRIGHTNESS)
            }
            MODE_COLOR -> {
                showColorSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_COLOR)
            }
            MODE_ERASER -> {
                showEraserSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_ERASER)
            }
            MODE_PERSPECTIVE -> {
                showPerspectiveSubOptions()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_PERSPECTIVE)
            }
            MODE_TEXT -> {
                showTextSubOptions()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_TEXT)
            }
            MODE_FILTER -> {
                showFilterSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_FILTER)
            }
            MODE_DRAW -> {
                showDrawSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_DRAW)
            }
            MODE_MAGIC_WAND -> {
                showMagicWandSubOptions()
                binding.cropImageView.resetPerspective()
                binding.cropImageView.setOperationMode(CropImageView.OPERATION_MODE_MAGIC_WAND)
            }
        }
        
        binding.subOptionPanel.visibility = View.VISIBLE
        binding.fabConfirm.visibility = View.VISIBLE
        binding.btnConfirm.visibility = View.GONE
    }
    
    private fun hideAllSubPanels() {
        binding.buttonOptionScrollView.visibility = View.VISIBLE
        binding.brightnessPanel.visibility = View.GONE
        binding.colorPanel.visibility = View.GONE
        binding.eraserPanel.visibility = View.GONE
        binding.textPanel.visibility = View.GONE
        binding.filterPanel.visibility = View.GONE
        binding.drawPanel.visibility = View.GONE
        binding.magicWandPanel.visibility = View.GONE
    }
    
    private fun resetFilterButtonStyles() {
        binding.btnFilterGaussianBlur.isSelected = false
        binding.btnFilterVintage.isSelected = false
        binding.btnFilterFisheye.isSelected = false
    }
    
    private fun showFilterSubOptions() {
        binding.buttonOptionScrollView.visibility = View.GONE
        binding.filterPanel.visibility = View.VISIBLE
        binding.cropImageView.resetFilter()
        resetFilterButtonStyles()
        isFilterProcessing = false
        setFilterButtonsEnabled(true)
    }
    
    private fun setFilterButtonsEnabled(enabled: Boolean) {
        binding.btnFilterGaussianBlur.isEnabled = enabled
        binding.btnFilterVintage.isEnabled = enabled
        binding.btnFilterFisheye.isEnabled = enabled
        binding.btnFilterCancel.isEnabled = enabled
        binding.btnFilterConfirm.isEnabled = enabled
    }
    
    private fun applyFilterAsync(filterType: Int, filterName: String) {
        if (isFilterProcessing) return
        
        val originalBitmap = binding.cropImageView.getOriginalBitmap() ?: return
        
        isFilterProcessing = true
        setFilterButtonsEnabled(false)
        
        val progressDialog = ProgressDialog(this).apply {
            setMessage("正在应用$filterName...")
            setCancelable(false)
            setProgressStyle(ProgressDialog.STYLE_SPINNER)
            show()
        }
        
        lifecycleScope.launch {
            try {
                val processedBitmap = withContext(Dispatchers.Default) {
                    when (filterType) {
                        CropImageView.FILTER_GAUSSIAN_BLUR -> {
                            applyGaussianBlurSync(originalBitmap)
                        }
                        CropImageView.FILTER_FISHEYE -> {
                            applyFisheyeSync(originalBitmap)
                        }
                        else -> null
                    }
                }
                
                withContext(Dispatchers.Main) {
                    progressDialog.dismiss()
                    resetFilterButtonStyles()
                    when (filterType) {
                        CropImageView.FILTER_GAUSSIAN_BLUR -> {
                            binding.btnFilterGaussianBlur.isSelected = true
                        }
                        CropImageView.FILTER_FISHEYE -> {
                            binding.btnFilterFisheye.isSelected = true
                        }
                    }
                    binding.cropImageView.setFilterWithPreview(filterType, processedBitmap)
                    Toast.makeText(this@MainActivity, "已应用$filterName", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    progressDialog.dismiss()
                    Toast.makeText(this@MainActivity, "应用滤镜失败: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isFilterProcessing = false
                    setFilterButtonsEnabled(true)
                }
            }
        }
    }
    
    private fun applyGaussianBlurSync(bitmap: Bitmap): Bitmap {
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
        
        boxBlurHorizontalSync(pixels, tempPixels, width, height, radius)
        boxBlurVerticalSync(tempPixels, resultPixels, width, height, radius)
        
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
    
    private fun boxBlurHorizontalSync(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int) {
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
    
    private fun boxBlurVerticalSync(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int) {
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
    
    private fun applyFisheyeSync(bitmap: Bitmap): Bitmap {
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
    
    private fun resetSubOptionButtonStyles() {
        binding.btnSubOption1.isSelected = false
        binding.btnSubOption2.isSelected = false
        binding.btnSubOption3.isSelected = false
        binding.btnSubOption4.isSelected = false
        binding.btnSubOption5.isSelected = false
    }
    
    private fun showCropSubOptions() {
        binding.btnSubOption1.text = "自由"
        binding.btnSubOption2.text = "1:1"
        binding.btnSubOption3.text = "3:4"
        binding.btnSubOption4.text = "4:3"
        binding.btnSubOption5.text = "16:9"
        
        binding.btnSubOption1.visibility = View.VISIBLE
        binding.btnSubOption2.visibility = View.VISIBLE
        binding.btnSubOption3.visibility = View.VISIBLE
        binding.btnSubOption4.visibility = View.VISIBLE
        binding.btnSubOption5.visibility = View.VISIBLE
        
        binding.btnSubOption1.isSelected = true
        activeSubOptionButton = binding.btnSubOption1
        
        binding.cropImageView.setFixedAspectRatio(false)
    }
    
    private fun showRotateSubOptions() {
        binding.btnSubOption1.text = "左旋"
        binding.btnSubOption2.text = "右旋"
        binding.btnSubOption3.text = "重置"
        binding.btnSubOption4.visibility = View.GONE
        binding.btnSubOption5.visibility = View.GONE
    }
    
    private fun showPerspectiveSubOptions() {
        binding.btnSubOption1.text = "自由"
        binding.btnSubOption2.text = "横向"
        binding.btnSubOption3.text = "纵向"
        binding.btnSubOption4.text = "中心"
        binding.btnSubOption5.text = "重置"
        
        binding.btnSubOption1.visibility = View.VISIBLE
        binding.btnSubOption2.visibility = View.VISIBLE
        binding.btnSubOption3.visibility = View.VISIBLE
        binding.btnSubOption4.visibility = View.VISIBLE
        binding.btnSubOption5.visibility = View.VISIBLE
    }
    
    private fun showBrightnessSubOptions() {
        binding.buttonOptionScrollView.visibility = View.GONE
        binding.brightnessPanel.visibility = View.VISIBLE
        
        val currentBrightness = binding.cropImageView.getBrightness().toInt()
        binding.seekBarBrightness.progress = currentBrightness + 100
        binding.tvBrightnessValue.text = currentBrightness.toString()
    }
    
    private fun showColorSubOptions() {
        binding.buttonOptionScrollView.visibility = View.VISIBLE
        binding.colorPanel.visibility = View.VISIBLE
        currentColorSubMode = COLOR_SUB_MODE_NONE
        
        binding.saturationSubPanel.visibility = View.GONE
        binding.warmthSubPanel.visibility = View.GONE
        binding.grayscaleSubPanel.visibility = View.GONE
        
        binding.btnSubOption1.text = "饱和度"
        binding.btnSubOption2.text = "色温"
        binding.btnSubOption3.text = "灰色"
        binding.btnSubOption4.visibility = View.GONE
        binding.btnSubOption5.visibility = View.GONE
        
        binding.btnSubOption1.visibility = View.VISIBLE
        binding.btnSubOption2.visibility = View.VISIBLE
        binding.btnSubOption3.visibility = View.VISIBLE
    }
    
    private fun showEraserSubOptions() {
        binding.buttonOptionScrollView.visibility = View.GONE
        binding.eraserPanel.visibility = View.VISIBLE
        
        val currentEraserSize = binding.cropImageView.getEraserSize().toInt()
        binding.seekBarEraserSize.progress = currentEraserSize
        binding.tvEraserSizeValue.text = currentEraserSize.toString()
    }
    
    private fun showDrawSubOptions() {
        binding.buttonOptionScrollView.visibility = View.GONE
        binding.drawPanel.visibility = View.VISIBLE
        
        val currentDrawSize = binding.cropImageView.getDrawSize().toInt()
        binding.seekBarDrawSize.progress = currentDrawSize
        binding.tvDrawSizeValue.text = currentDrawSize.toString()
        
        setupColorSelector()
    }
    
    private fun showMagicWandSubOptions() {
        binding.buttonOptionScrollView.visibility = View.GONE
        binding.magicWandPanel.visibility = View.VISIBLE
        
        binding.cropImageView.resetMagicWand()
        binding.cropImageView.setMagicWandTolerance(currentTolerance.toFloat())
        binding.seekBarTolerance.progress = currentTolerance
        binding.tvToleranceValue.text = currentTolerance.toString()
    }
    
    private fun setupColorSelector() {
        val colorViews = listOf(
            binding.colorRed,
            binding.colorOrange,
            binding.colorYellow,
            binding.colorGreen,
            binding.colorBlue,
            binding.colorPurple,
            binding.colorBlack,
            binding.colorWhite
        )
        
        for (colorView in colorViews) {
            colorView.setOnClickListener {
                val colorTag = it.tag as String
                val color = android.graphics.Color.parseColor(colorTag)
                binding.cropImageView.setDrawColor(color)
                
                for (view in colorViews) {
                    view.alpha = 0.5f
                }
                it.alpha = 1.0f
            }
        }
        
        colorViews[0].alpha = 1.0f
    }
    
    private fun showTextSubOptions() {
        binding.buttonOptionScrollView.visibility = View.GONE
        binding.textPanel.visibility = View.VISIBLE
        
        binding.btnFontSelect.text = FONTS[currentFontIndex]
        binding.seekBarTextSize.progress = currentTextSize
        binding.tvTextSizeValue.text = currentTextSize.toString()
        binding.etTextInput.setText(DEFAULT_TEXT)
        
        binding.cropImageView.createTextBox()
    }
    
    private fun showFontSelector() {
        val listPopupWindow = ListPopupWindow(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, FONTS)
        listPopupWindow.setAdapter(adapter)
        listPopupWindow.anchorView = binding.btnFontSelect
        listPopupWindow.setModal(true)
        
        listPopupWindow.setOnItemClickListener { _, _, position, _ ->
            currentFontIndex = position
            binding.btnFontSelect.text = FONTS[position]
            binding.cropImageView.setFontStyle(position)
            listPopupWindow.dismiss()
        }
        
        listPopupWindow.show()
    }
    
    private fun handleSubOptionClick(optionIndex: Int) {
        when (currentMode) {
            MODE_CROP -> {
                handleCropSubOption(optionIndex)
            }
            MODE_ROTATE -> {
                handleRotateSubOption(optionIndex)
            }
            MODE_PERSPECTIVE -> {
                handlePerspectiveSubOption(optionIndex)
            }
            MODE_COLOR -> {
                handleColorSubOption(optionIndex)
            }
        }
    }
    
    private fun handleColorSubOption(optionIndex: Int) {
        resetSubOptionButtonStyles()
        currentColorSubMode = optionIndex
        
        binding.saturationSubPanel.visibility = View.GONE
        binding.warmthSubPanel.visibility = View.GONE
        binding.grayscaleSubPanel.visibility = View.GONE
        
        when (optionIndex) {
            COLOR_SUB_MODE_SATURATION -> {
                binding.btnSubOption1.isSelected = true
                binding.saturationSubPanel.visibility = View.VISIBLE
                
                val currentSaturation = binding.cropImageView.getSaturation().toInt()
                binding.seekBarSaturation.progress = currentSaturation + 100
                binding.tvSaturationValue.text = currentSaturation.toString()
            }
            COLOR_SUB_MODE_WARMTH -> {
                binding.btnSubOption2.isSelected = true
                binding.warmthSubPanel.visibility = View.VISIBLE
                
                val currentWarmth = binding.cropImageView.getWarmth().toInt()
                binding.seekBarWarmth.progress = currentWarmth + 100
                binding.tvWarmthValue.text = currentWarmth.toString()
            }
            COLOR_SUB_MODE_GRAYSCALE -> {
                binding.btnSubOption3.isSelected = true
                binding.grayscaleSubPanel.visibility = View.VISIBLE
                
                val currentGrayscale = binding.cropImageView.getGrayscale().toInt()
                binding.seekBarGrayscale.progress = currentGrayscale
                binding.tvGrayscaleValue.text = currentGrayscale.toString()
            }
        }
    }
    
    private fun handleCropSubOption(optionIndex: Int) {
        resetSubOptionButtonStyles()
        
        when (optionIndex) {
            1 -> {
                binding.btnSubOption1.isSelected = true
                binding.cropImageView.setFixedAspectRatio(false)
                Toast.makeText(this, "已选择自由比例", Toast.LENGTH_SHORT).show()
            }
            2 -> {
                binding.btnSubOption2.isSelected = true
                binding.cropImageView.setAspectRatio(1, 1)
                binding.cropImageView.setFixedAspectRatio(true)
                Toast.makeText(this, "已选择1:1", Toast.LENGTH_SHORT).show()
            }
            3 -> {
                binding.btnSubOption3.isSelected = true
                binding.cropImageView.setAspectRatio(3, 4)
                binding.cropImageView.setFixedAspectRatio(true)
                Toast.makeText(this, "已选择3:4", Toast.LENGTH_SHORT).show()
            }
            4 -> {
                binding.btnSubOption4.isSelected = true
                binding.cropImageView.setAspectRatio(4, 3)
                binding.cropImageView.setFixedAspectRatio(true)
                Toast.makeText(this, "已选择4:3", Toast.LENGTH_SHORT).show()
            }
            5 -> {
                binding.btnSubOption5.isSelected = true
                binding.cropImageView.setAspectRatio(16, 9)
                binding.cropImageView.setFixedAspectRatio(true)
                Toast.makeText(this, "已选择16:9", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun handleRotateSubOption(optionIndex: Int) {
        when (optionIndex) {
            1 -> {
                binding.cropImageView.rotateNegative90Degrees()
                Toast.makeText(this, "向左旋转90度", Toast.LENGTH_SHORT).show()
            }
            2 -> {
                binding.cropImageView.rotate90Degrees()
                Toast.makeText(this, "向右旋转90度", Toast.LENGTH_SHORT).show()
            }
            3 -> {
                binding.cropImageView.resetRotation()
                Toast.makeText(this, "重置旋转", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun handlePerspectiveSubOption(optionIndex: Int) {
        resetSubOptionButtonStyles()
        
        when (optionIndex) {
            1 -> {
                binding.btnSubOption1.isSelected = true
                binding.cropImageView.setPerspectiveMode(CropImageView.PERSPECTIVE_MODE_FREE)
                Toast.makeText(this, "自由矫正模式", Toast.LENGTH_SHORT).show()
            }
            2 -> {
                binding.btnSubOption2.isSelected = true
                binding.cropImageView.setPerspectiveMode(CropImageView.PERSPECTIVE_MODE_HORIZONTAL)
                Toast.makeText(this, "横向矫正模式", Toast.LENGTH_SHORT).show()
            }
            3 -> {
                binding.btnSubOption3.isSelected = true
                binding.cropImageView.setPerspectiveMode(CropImageView.PERSPECTIVE_MODE_VERTICAL)
                Toast.makeText(this, "纵向矫正模式", Toast.LENGTH_SHORT).show()
            }
            4 -> {
                binding.btnSubOption4.isSelected = true
                binding.cropImageView.setPerspectiveMode(CropImageView.PERSPECTIVE_MODE_CENTER)
                Toast.makeText(this, "中心矫正模式", Toast.LENGTH_SHORT).show()
            }
            5 -> {
                binding.btnSubOption5.isSelected = true
                binding.cropImageView.resetPerspective()
                Toast.makeText(this, "重置矫正", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showPlaceholderMode() {
        binding.ivPlaceholder.visibility = View.VISIBLE
        binding.cropImageView.visibility = View.GONE
        binding.ivPreview.visibility = View.GONE
        
        binding.btnGallery.visibility = View.VISIBLE
        binding.btnCamera.visibility = View.VISIBLE
        binding.btnCrop.visibility = View.GONE
        binding.btnRotate.visibility = View.GONE
        binding.btnBrightness.visibility = View.GONE
        binding.btnPerspective.visibility = View.GONE
        binding.btnCancel.visibility = View.GONE
        binding.btnConfirm.visibility = View.GONE
        binding.subOptionPanel.visibility = View.GONE
        binding.fabConfirm.visibility = View.GONE
        binding.btnSave.visibility = View.GONE
        
        currentMode = MODE_NONE
        currentBitmap = null
        croppedBitmap = null
    }

    private fun showCropMode() {
        binding.ivPlaceholder.visibility = View.GONE
        binding.cropImageView.visibility = View.VISIBLE
        binding.ivPreview.visibility = View.GONE
        
        binding.btnGallery.visibility = View.GONE
        binding.btnCamera.visibility = View.GONE
        binding.btnCrop.visibility = View.VISIBLE
        binding.btnRotate.visibility = View.VISIBLE
        binding.btnBrightness.visibility = View.VISIBLE
        binding.btnColor.visibility = View.VISIBLE
        binding.btnEraser.visibility = View.VISIBLE
        binding.btnPerspective.visibility = View.VISIBLE
        binding.btnText.visibility = View.VISIBLE
        binding.btnFilter.visibility = View.VISIBLE
        binding.btnDraw.visibility = View.VISIBLE
        binding.btnMagicWand.visibility = View.VISIBLE
        binding.btnCancel.visibility = View.VISIBLE
        binding.btnConfirm.visibility = View.VISIBLE
        binding.fabConfirm.visibility = View.GONE
        binding.btnSave.visibility = View.VISIBLE
        
        currentMode = MODE_NONE
        currentColorSubMode = COLOR_SUB_MODE_NONE
        binding.subOptionPanel.visibility = View.GONE
        
        binding.cropImageView.resetPerspective()
        binding.cropImageView.resetOperationMode()
        binding.cropImageView.resetFilter()
    }
    
    private fun resetToCropMode() {
        binding.cropImageView.resetPerspective()
        showCropMode()
    }

    private fun showPreviewMode() {
        binding.ivPlaceholder.visibility = View.GONE
        binding.cropImageView.visibility = View.GONE
        binding.ivPreview.visibility = View.VISIBLE
        
        binding.btnGallery.visibility = View.VISIBLE
        binding.btnCamera.visibility = View.VISIBLE
        binding.btnCrop.visibility = View.GONE
        binding.btnRotate.visibility = View.GONE
        binding.btnBrightness.visibility = View.GONE
        binding.btnPerspective.visibility = View.GONE
        binding.btnCancel.visibility = View.GONE
        binding.btnConfirm.visibility = View.GONE
        binding.subOptionPanel.visibility = View.GONE
        binding.fabConfirm.visibility = View.GONE
        binding.btnSave.visibility = View.VISIBLE
    }

    private fun confirmCrop() {
        currentBitmap?.let {
            val resultBitmap = when (currentMode) {
                MODE_BRIGHTNESS -> {
                    binding.cropImageView.getBitmapWithBrightness()
                }
                MODE_COLOR -> {
                    binding.cropImageView.getBitmapWithColorAdjustments()
                }
                MODE_ERASER -> {
                    binding.cropImageView.getBitmapWithEraser()
                }
                MODE_TEXT -> {
                    binding.cropImageView.getBitmapWithText()
                }
                MODE_FILTER -> {
                    binding.cropImageView.getBitmapWithFilter()
                }
                MODE_DRAW -> {
                    binding.cropImageView.getBitmapWithDraw()
                }
                MODE_MAGIC_WAND -> {
                    binding.cropImageView.getBitmapWithMagicWand()
                }
                else -> {
                    binding.cropImageView.getCroppedBitmap()
                }
            }
            
            if (resultBitmap != null) {
                currentBitmap = resultBitmap
                croppedBitmap = resultBitmap
                binding.cropImageView.setImageBitmap(resultBitmap)
                
                if (currentMode == MODE_BRIGHTNESS) {
                    binding.cropImageView.resetBrightness()
                } else if (currentMode == MODE_COLOR) {
                    binding.cropImageView.resetColorAdjustments()
                } else if (currentMode == MODE_ERASER) {
                    binding.cropImageView.resetEraser()
                } else if (currentMode == MODE_FILTER) {
                    binding.cropImageView.resetFilter()
                } else if (currentMode == MODE_DRAW) {
                    binding.cropImageView.resetDraw()
                } else if (currentMode == MODE_MAGIC_WAND) {
                    binding.cropImageView.resetMagicWand()
                }
                
                showCropMode()
                Toast.makeText(this, "操作完成，可以继续进行其他编辑", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "操作失败，请确保区域有效", Toast.LENGTH_SHORT).show()
            }
        } ?: run {
            Toast.makeText(this, "请先选择一张图片", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveCurrentImage() {
        currentBitmap?.let {
            saveBitmapToGallery(it)
        } ?: run {
            Toast.makeText(this, "请先选择或编辑一张图片", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveBitmapToGallery(bitmap: Bitmap) {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val displayName = "EDIT_$timeStamp"
        val mimeType = "image/jpeg"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val uri = contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )

            uri?.let { imageUri ->
                try {
                    val outputStream: OutputStream? = contentResolver.openOutputStream(imageUri)
                    outputStream?.use {
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it)
                    }

                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(imageUri, contentValues, null, null)

                    Toast.makeText(this, "图片已保存到相册", Toast.LENGTH_SHORT).show()
                    notifyGallery(imageUri)
                    showPlaceholderMode()
                } catch (e: Exception) {
                    Toast.makeText(this, "保存失败: ${e.message}", Toast.LENGTH_SHORT).show()
                    e.printStackTrace()
                }
            } ?: run {
                Toast.makeText(this, "保存失败，无法创建文件", Toast.LENGTH_SHORT).show()
            }
        } else {
            try {
                val storageDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                if (!storageDir.exists()) {
                    storageDir.mkdirs()
                }

                val imageFile = File(storageDir, "$displayName.jpg")
                val outputStream = imageFile.outputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
                outputStream.close()

                val uri = Uri.fromFile(imageFile)
                notifyGallery(uri)

                Toast.makeText(this, "图片已保存到相册", Toast.LENGTH_SHORT).show()
                showPlaceholderMode()
            } catch (e: Exception) {
                Toast.makeText(this, "保存失败: ${e.message}", Toast.LENGTH_SHORT).show()
                e.printStackTrace()
            }
        }
    }

    private fun notifyGallery(uri: Uri) {
        val mediaScanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE)
        mediaScanIntent.data = uri
        sendBroadcast(mediaScanIntent)
    }
}
