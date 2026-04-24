package com.example.helloandroid

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import com.example.helloandroid.databinding.ActivityMainBinding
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
    private var aspectRatioIndex = 0
    private val aspectRatios = listOf(
        "自由" to Pair(0, 0),
        "1:1" to Pair(1, 1),
        "3:4" to Pair(3, 4),
        "4:3" to Pair(4, 3),
        "9:16" to Pair(9, 16),
        "16:9" to Pair(16, 9)
    )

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
                // 拍照成功，显示图片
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

        // 检查并请求必要的权限
        checkAndRequestPermissions()

        // 设置按钮点击事件
        binding.btnGallery.setOnClickListener {
            openGallery()
        }

        binding.btnCamera.setOnClickListener {
            openCamera()
        }

        binding.btnRotateLeft.setOnClickListener {
            binding.cropImageView.rotateNegative90Degrees()
        }

        binding.btnRotateRight.setOnClickListener {
            binding.cropImageView.rotate90Degrees()
        }

        binding.btnCrop.setOnClickListener {
            showAspectRatioMenu()
        }

        binding.btnCancel.setOnClickListener {
            showPlaceholderMode()
        }

        binding.fabConfirm.setOnClickListener {
            confirmCrop()
        }

        binding.btnRetake.setOnClickListener {
            showCropMode()
        }

        binding.btnSave.setOnClickListener {
            saveCroppedImage()
        }

        // 初始显示占位图
        showPlaceholderMode()
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf<String>()

        // 检查相机权限
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(Manifest.permission.CAMERA)
        }

        // 检查存储权限（对于 Android 10+ 可能需要不同的处理方式）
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
            // 错误发生
            Toast.makeText(this, "创建图片文件失败: ${ex.message}", Toast.LENGTH_SHORT).show()
        }
    }

    @Throws(IOException::class)
    private fun createImageFile(): File {
        // 创建图片文件名
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir: File? = getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        return File.createTempFile(
            "JPEG_${timeStamp}_",
            ".jpg",
            storageDir
        ).apply {
            // 保存文件路径用于 ACTION_VIEW intents
            currentPhotoPath = absolutePath
        }
    }

    private fun loadImage(uri: Uri) {
        try {
            // 尝试使用 Bitmap 方式加载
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

    private fun showPlaceholderMode() {
        binding.ivPlaceholder.visibility = View.VISIBLE
        binding.cropImageView.visibility = View.GONE
        binding.ivPreview.visibility = View.GONE
        binding.fabConfirm.visibility = View.GONE
        binding.cropButtonRow.visibility = View.GONE
        binding.previewButtonRow.visibility = View.GONE
        currentBitmap = null
        croppedBitmap = null
    }

    private fun showCropMode() {
        binding.ivPlaceholder.visibility = View.GONE
        binding.cropImageView.visibility = View.VISIBLE
        binding.ivPreview.visibility = View.GONE
        binding.fabConfirm.visibility = View.VISIBLE
        binding.cropButtonRow.visibility = View.VISIBLE
        binding.previewButtonRow.visibility = View.GONE
    }

    private fun showPreviewMode() {
        binding.ivPlaceholder.visibility = View.GONE
        binding.cropImageView.visibility = View.GONE
        binding.ivPreview.visibility = View.VISIBLE
        binding.fabConfirm.visibility = View.GONE
        binding.cropButtonRow.visibility = View.GONE
        binding.previewButtonRow.visibility = View.VISIBLE
    }

    private fun showAspectRatioMenu() {
        val popup = ListPopupWindow(this)
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            aspectRatios.map { it.first }
        )
        popup.setAdapter(adapter)
        popup.anchorView = binding.btnCrop
        popup.setDropDownGravity(android.view.Gravity.TOP)
        popup.setOnItemClickListener { _, _, position, _ ->
            aspectRatioIndex = position
            val (label, ratio) = aspectRatios[position]
            if (ratio.first == 0 && ratio.second == 0) {
                binding.cropImageView.setFixedAspectRatio(false)
            } else {
                binding.cropImageView.setAspectRatio(ratio.first, ratio.second)
                binding.cropImageView.setFixedAspectRatio(true)
            }
            Toast.makeText(this, "已选择比例: $label", Toast.LENGTH_SHORT).show()
            popup.dismiss()
        }
        popup.show()
    }

    private fun confirmCrop() {
        currentBitmap?.let {
            val cropped = binding.cropImageView.getCroppedBitmap()
            if (cropped != null) {
                croppedBitmap = cropped
                binding.ivPreview.setImageBitmap(cropped)
                showPreviewMode()
                Toast.makeText(this, "裁剪确认完成", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "裁剪失败，请确保裁剪区域有效", Toast.LENGTH_SHORT).show()
            }
        } ?: run {
            Toast.makeText(this, "请先选择一张图片", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveCroppedImage() {
        croppedBitmap?.let {
            saveBitmapToGallery(it)
        } ?: run {
            Toast.makeText(this, "请先确认裁剪", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveBitmapToGallery(bitmap: Bitmap) {
        val timeStamp: String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val displayName = "CROP_$timeStamp"
        val mimeType = "image/jpeg"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ 使用 MediaStore API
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
            // Android 9 及以下版本
            try {
                val storageDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                if (!storageDir.exists()) {
                    storageDir.mkdirs()
                }

                val imageFile = File(storageDir, "$displayName.jpg")
                val outputStream = imageFile.outputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
                outputStream.close()

                // 通知相册更新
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
