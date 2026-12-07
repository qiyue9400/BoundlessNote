package com.boundlessnote.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.boundlessnote.app.engine.TiledCanvasRenderer
import com.boundlessnote.app.model.ImageItem
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.NoteMode
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.model.newId
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min

class ExportImportManager(
    private val context: Context,
    private val repository: NoteRepository,
    private val bitmapCache: BitmapAssetCache
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun renderAndSaveThumbnail(doc: NoteDocument): File {
        val thumbW = 480
        val thumbH = 320
        val region = when {
            doc.mode == NoteMode.PAGED -> WorldRect(0f, 0f, doc.effectivePageWidth(), doc.effectivePageHeight())
            doc.frames.isNotEmpty() -> doc.frames.minByOrNull { it.order }!!.bounds.expanded(32f)
            else -> {
                val content = doc.computeContentBounds()
                if (content.isEmpty) WorldRect(0f, 0f, 960f, 640f)
                else content.expanded(48f)
            }
        }

        val renderer = TiledCanvasRenderer { assetPath -> bitmapCache.getBitmap(doc.id, assetPath) }
        val bmp = Bitmap.createBitmap(thumbW, thumbH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderer.renderDirectRegion(
            canvas = canvas,
            doc = doc,
            worldRegion = region,
            targetWidthPx = thumbW,
            targetHeightPx = thumbH,
            forceLightExport = false,
            pageTemplateOverride = if (doc.mode == NoteMode.PAGED) doc.templateForPage(0) else null
        )

        val outFile = repository.noteThumbnailFile(doc.id)
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
        }
        bmp.recycle()
        return outFile
    }

    fun exportToPng(
        doc: NoteDocument,
        region: WorldRect? = null,
        forceLightPaper: Boolean = false
    ): File {
        val targetRegion = region ?: run {
            val content = doc.computeContentBounds()
            if (content.isEmpty) WorldRect(0f, 0f, 1280f, 800f) else content.expanded(64f)
        }
        val aspect = targetRegion.width / max(1f, targetRegion.height)
        val maxEdge = 2400
        val widthPx: Int
        val heightPx: Int
        if (aspect >= 1f) {
            widthPx = maxEdge
            heightPx = (maxEdge / aspect).toInt().coerceIn(480, maxEdge)
        } else {
            heightPx = maxEdge
            widthPx = (maxEdge * aspect).toInt().coerceIn(480, maxEdge)
        }

        val renderer = TiledCanvasRenderer { assetPath -> bitmapCache.getBitmap(doc.id, assetPath) }
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderer.renderDirectRegion(
            canvas = canvas,
            doc = doc,
            worldRegion = targetRegion,
            targetWidthPx = widthPx,
            targetHeightPx = heightPx,
            forceLightExport = forceLightPaper
        )

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = sanitizeFileName(doc.title)
        val outFile = File(exportsDir, "${safeTitle}_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()
        return outFile
    }

    fun exportToPdf(
        doc: NoteDocument,
        forceLightPaper: Boolean = true
    ): File {
        val pdf = PdfDocument()
        val renderer = TiledCanvasRenderer { assetPath -> bitmapCache.getBitmap(doc.id, assetPath) }

        val regions: List<WorldRect> = when {
            doc.mode == NoteMode.PAGED -> {
                val pw = doc.effectivePageWidth()
                val ph = doc.effectivePageHeight()
                (0 until max(1, doc.pageCount)).map { idx ->
                    val y0 = idx * (ph + TiledCanvasRenderer.PAGED_GAP_WORLD)
                    WorldRect(0f, y0, pw, y0 + ph)
                }
            }
            doc.frames.isNotEmpty() -> {
                doc.frames.sortedBy { it.order }.map { it.bounds.expanded(24f) }
            }
            else -> {
                val content = doc.computeContentBounds()
                listOf(if (content.isEmpty) WorldRect(0f, 0f, 1190f, 842f) else content.expanded(56f))
            }
        }

        try {
            regions.forEachIndexed { idx, region ->
                val isLandscape = region.width >= region.height
                val pageW = if (isLandscape) 1190 else 842
                val pageH = if (isLandscape) 842 else 1190
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                val page = pdf.startPage(pageInfo)
                renderer.renderDirectRegion(
                    canvas = page.canvas,
                    doc = doc,
                    worldRegion = region,
                    targetWidthPx = pageW,
                    targetHeightPx = pageH,
                    forceLightExport = forceLightPaper,
                    pageTemplateOverride = if (doc.mode == NoteMode.PAGED) doc.templateForPage(idx) else null
                )
                pdf.finishPage(page)
            }

            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeTitle = sanitizeFileName(doc.title)
            val outFile = File(exportsDir, "${safeTitle}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { fos ->
                pdf.writeTo(fos)
            }
            return outFile
        } finally {
            pdf.close()
        }
    }

    fun importImageFromUri(
        noteId: String,
        uri: Uri,
        worldX: Float,
        worldY: Float
    ): ImageItem? {
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: return null

        val maxSide = 2048
        val scale = min(1f, maxSide.toFloat() / max(rawBitmap.width, rawBitmap.height).toFloat())
        val finalBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                rawBitmap,
                (rawBitmap.width * scale).toInt().coerceAtLeast(1),
                (rawBitmap.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { rawBitmap.recycle() }
        } else {
            rawBitmap
        }

        val assetName = "img_${newId()}.png"
        val outFile = repository.resolveAssetFile(noteId, assetName)
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { fos ->
            finalBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }

        val displayMaxW = 460f
        val dispScale = min(1f, displayMaxW / max(1, finalBitmap.width).toFloat())
        val w = finalBitmap.width * dispScale
        val h = finalBitmap.height * dispScale
        finalBitmap.recycle()

        return ImageItem(
            x = worldX - w * 0.5f,
            y = worldY - h * 0.5f,
            width = w,
            height = h,
            assetPath = assetName
        )
    }

    /**
     * Renders pages from a local PDF file using Android PdfRenderer and lays them out as
     * high-clarity annotatable ImageItems directly on the infinite canvas or paged notebook.
     */
    fun importPdfPagesFromUri(
        noteId: String,
        uri: Uri,
        startWorldX: Float,
        startWorldY: Float,
        maxPages: Int = 20
    ): List<ImageItem> {
        val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList()
        val items = ArrayList<ImageItem>()

        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { pdfRenderer ->
                val count = min(pdfRenderer.pageCount, maxPages)
                var cursorX = startWorldX
                val targetWorldW = 540f
                val gap = 44f

                for (i in 0 until count) {
                    pdfRenderer.openPage(i).use { page ->
                        val renderScale = (1400f / max(1, page.width)).coerceIn(1.2f, 2.5f)
                        val bmpW = (page.width * renderScale).toInt().coerceIn(300, 1800)
                        val bmpH = (page.height * renderScale).toInt().coerceIn(300, 2400)
                        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val assetName = "pdf_${newId()}_p${i + 1}.png"
                        val outFile = repository.resolveAssetFile(noteId, assetName)
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 92, fos)
                        }
                        bmp.recycle()

                        val aspect = page.height.toFloat() / max(1, page.width).toFloat()
                        val worldH = targetWorldW * aspect
                        items.add(
                            ImageItem(
                                x = cursorX,
                                y = startWorldY,
                                width = targetWorldW,
                                height = worldH,
                                assetPath = assetName,
                                isPdfPage = true,
                                pdfPageLabel = "PDF 第${i + 1}页"
                            )
                        )
                        cursorX += targetWorldW + gap
                    }
                }
            }
        }
        return items
    }

    fun exportBnoteArchive(doc: NoteDocument): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = sanitizeFileName(doc.title)
        val outFile = File(exportsDir, "${safeTitle}.bnote")

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            zos.putNextEntry(ZipEntry("document.json"))
            zos.write(json.encodeToString(doc).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val assetsDir = repository.noteAssetsDir(doc.id)
            assetsDir.listFiles()?.forEach { assetFile ->
                if (assetFile.isFile) {
                    zos.putNextEntry(ZipEntry("assets/${assetFile.name}"))
                    assetFile.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        return outFile
    }

    fun importBnoteArchive(uri: Uri): NoteDocument? {
        val newNoteId = newId()
        val assetsDir = repository.noteAssetsDir(newNoteId)
        var parsedDoc: NoteDocument? = null

        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.replace("\\", "/")
                    if (!entry.isDirectory && !name.contains("..")) {
                        when {
                            name == "document.json" -> {
                                val text = zis.readBytes().toString(Charsets.UTF_8)
                                parsedDoc = json.decodeFromString<NoteDocument>(text)
                            }
                            name.startsWith("assets/") -> {
                                val cleanName = name.removePrefix("assets/").substringAfterLast("/")
                                if (cleanName.isNotBlank()) {
                                    val dest = File(assetsDir, cleanName)
                                    FileOutputStream(dest).use { fos -> zis.copyTo(fos) }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val doc = parsedDoc?.copy(
            id = newNoteId,
            updatedAt = System.currentTimeMillis()
        ) ?: return null
        repository.saveDocument(doc)
        renderAndSaveThumbnail(doc)
        return doc
    }

    private fun sanitizeFileName(title: String): String {
        val clean = title.trim().replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
        return clean.ifBlank { "BoundlessNote" }.take(40)
    }
}
