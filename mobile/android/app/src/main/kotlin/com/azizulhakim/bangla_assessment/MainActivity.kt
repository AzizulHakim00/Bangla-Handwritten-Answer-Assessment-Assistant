package com.azizulhakim.bangla_assessment

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class MainActivity : FlutterActivity() {
    private data class Pending(
        val request: Int,
        val result: MethodChannel.Result,
        val file: File? = null,
    )

    private var pending: Pending? = null
    private val io = Executors.newSingleThreadExecutor()

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        io.execute {
            val expired = System.currentTimeMillis() - 24 * 60 * 60 * 1000
            for (folder in listOf("assessment-imports", "assessment-camera", "assessment-exports")) {
                File(cacheDir, folder).listFiles()?.filter { it.lastModified() < expired }
                    ?.forEach { it.deleteRecursively() }
            }
        }
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "bangla_assessment/files")
            .setMethodCallHandler { call, result ->
                if (call.method == "exportDirectory") {
                    val directory = File(cacheDir, "assessment-exports")
                    if (directory.isDirectory || directory.mkdirs()) result.success(directory.path)
                    else result.error("STORAGE", "The device could not prepare temporary storage.", null)
                    return@setMethodCallHandler
                }
                if (pending != null) {
                    result.error("BUSY", "Finish the current file action first.", null)
                    return@setMethodCallHandler
                }
                try {
                    when (call.method) {
                        "pick" -> {
                            val zip = call.argument<Boolean>("zip") == true
                            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .setType(if (zip) "application/zip" else "*/*")
                                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, !zip && call.argument<Boolean>("multiple") == true)
                            if (!zip) intent.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/jpeg", "image/png"))
                            open(intent, Pending(PICK, result))
                        }
                        "photo" -> {
                            val directory = File(cacheDir, "assessment-camera").apply { mkdirs() }
                            val file = File.createTempFile("answer-", ".jpg", directory)
                            val uri = FileProvider.getUriForFile(this, "${packageName}.documents", file)
                            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                                .putExtra(MediaStore.EXTRA_OUTPUT, uri)
                                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                .apply { clipData = ClipData.newRawUri("Answer photo", uri) }
                            open(intent, Pending(PHOTO, result, file))
                        }
                        "save" -> {
                            val path = call.argument<String>("path")
                            val name = call.argument<String>("name")
                            val mime = call.argument<String>("mime")
                            if (path == null || name == null || mime == null) {
                                result.error("FILE", "The export is incomplete.", null)
                                return@setMethodCallHandler
                            }
                            val source = File(path).canonicalFile
                            val folder = File(cacheDir, "assessment-exports").canonicalFile
                            if (!source.path.startsWith(folder.path + File.separator) || !source.isFile) {
                                result.error("FILE", "The export file is unavailable.", null)
                                return@setMethodCallHandler
                            }
                            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .setType(mime)
                                .putExtra(Intent.EXTRA_TITLE, name)
                            open(intent, Pending(SAVE, result, source))
                        }
                        else -> result.notImplemented()
                    }
                } catch (_: IOException) {
                    result.error("STORAGE", "The device could not prepare temporary storage.", null)
                } catch (_: SecurityException) {
                    result.error("STORAGE", "The device denied this file action.", null)
                }
            }
    }

    @Suppress("DEPRECATION")
    private fun open(intent: Intent, action: Pending) {
        pending = action
        try {
            startActivityForResult(intent, action.request)
        } catch (_: ActivityNotFoundException) {
            pending = null
            if (action.request == PHOTO) action.file?.delete()
            action.result.error("UNAVAILABLE", "This device has no app that can handle that action.", null)
        } catch (_: SecurityException) {
            pending = null
            if (action.request == PHOTO) action.file?.delete()
            action.result.error("STORAGE", "The device denied this file action.", null)
        }
    }

    @Deprecated("Handled here for the document and camera intents")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val action = pending?.takeIf { it.request == requestCode } ?: return
        pending = null
        if (resultCode != Activity.RESULT_OK) {
            if (requestCode == PHOTO) action.file?.delete()
            action.result.success(if (requestCode == SAVE) false else null)
            return
        }
        io.execute {
            try {
                val value: Any = when (requestCode) {
                    PICK -> importDocuments(data)
                    PHOTO -> {
                        val file = action.file ?: throw IOException()
                        if (file.length() !in 1..MAX_SIZE) {
                            file.delete()
                            throw FileTooLarge()
                        }
                        fileInfo(file, file.name)
                    }
                    SAVE -> {
                        val uri = data?.data ?: throw IOException()
                        val input = action.file ?: throw IOException()
                        contentResolver.openOutputStream(uri, "w")?.use { destination ->
                            input.inputStream().use { it.copyTo(destination) }
                        } ?: throw IOException()
                        true
                    }
                    else -> throw IOException()
                }
                runOnUiThread { action.result.success(value) }
            } catch (_: FileTooLarge) {
                runOnUiThread { action.result.error("SIZE", "Choose up to 10 non-empty files, each 20 MB or smaller.", null) }
            } catch (_: IOException) {
                runOnUiThread { action.result.error("FILE", "The device could not read or save the selected file.", null) }
            } catch (_: SecurityException) {
                runOnUiThread { action.result.error("FILE", "The device denied access to the selected file.", null) }
            }
        }
    }

    private fun importDocuments(intent: Intent?): List<Map<String, Any>> {
        val clips = intent?.clipData
        val uris = if (clips != null) {
            if (clips.itemCount > 10) throw FileTooLarge()
            (0 until clips.itemCount).map { clips.getItemAt(it).uri }
        } else listOfNotNull(intent?.data)
        val directory = File(cacheDir, "assessment-imports").apply { mkdirs() }
        val imported = mutableListOf<File>()
        try {
            return uris.map { uri ->
                val target = File.createTempFile("script-", ".tmp", directory)
                imported.add(target)
                contentResolver.openInputStream(uri)?.use { source ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        var size = 0L
                        while (true) {
                            val count = source.read(buffer)
                            if (count == -1) break
                            size += count
                            if (size > MAX_SIZE) throw FileTooLarge()
                            output.write(buffer, 0, count)
                        }
                        if (size == 0L) throw FileTooLarge()
                    }
                } ?: throw IOException()
                fileInfo(target, displayName(uri))
            }
        } catch (failure: Exception) {
            imported.forEach { it.delete() }
            throw failure
        }
    }

    private fun displayName(uri: Uri): String =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.take(200) else null
        } ?: "assessment-document"

    private fun fileInfo(file: File, name: String): Map<String, Any> =
        mapOf("path" to file.path, "name" to name, "size" to file.length())

    override fun onDestroy() {
        pending?.takeIf { it.request == PHOTO }?.file?.delete()
        pending = null
        io.shutdown()
        super.onDestroy()
    }

    private class FileTooLarge : IOException()

    private companion object {
        const val PICK = 311
        const val PHOTO = 312
        const val SAVE = 313
        const val MAX_SIZE = 20L * 1024L * 1024L
    }
}
