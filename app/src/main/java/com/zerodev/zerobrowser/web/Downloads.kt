package com.zerodev.zerobrowser.web

import android.app.Notification
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import com.zerodev.zerobrowser.MainActivity
import com.zerodev.zerobrowser.ZeroApp
import com.zerodev.zerobrowser.core.*
import com.zerodev.zerobrowser.data.DownloadItem
import kotlinx.coroutines.*
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLConnection
import kotlin.coroutines.coroutineContext

object Downloads {
    private val app get() = ZeroApp.instance

    fun enqueue(r: DlRequest) {
        app.scope.launch(Dispatchers.IO) {
            val id = app.db.downloads().insert(DownloadItem(url = r.url, fileName = r.fileName, mime = r.mime ?: "", ua = r.ua,
                referer = r.referer ?: "", cookie = r.cookie ?: "", total = r.len, status = "QUEUED", category = Cat.of(r.fileName)))
            start(id)
        }
    }

    fun start(id: Long) {
        WorkManager.getInstance(app).enqueueUniqueWork("dl_$id", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DownloadWorker>().setInputData(workDataOf("id" to id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    fun pause(id: Long) { app.scope.launch(Dispatchers.IO) { app.db.downloads().setStatus(id, "PAUSED"); WorkManager.getInstance(app).cancelUniqueWork("dl_$id") } }

    fun remove(item: DownloadItem, deleteFile: Boolean) {
        app.scope.launch(Dispatchers.IO) {
            WorkManager.getInstance(app).cancelUniqueWork("dl_${item.id}")
            File(app.cacheDir, "dl/${item.id}.part").delete()
            if (deleteFile && item.uri.isNotBlank()) try {
                val u = Uri.parse(item.uri)
                if (DocumentsContract.isDocumentUri(app, u)) DocumentsContract.deleteDocument(app.contentResolver, u) else app.contentResolver.delete(u, null, null)
            } catch (_: Exception) {}
            app.db.downloads().delete(item.id)
        }
    }

    fun open(ctx: Context, item: DownloadItem) {
        if (item.uri.isBlank()) return
        if (Cat.of(item.fileName) == "Apps") {
            toast(tr("لأمانك لا يقوم ZERO بتثبيت ملفات APK مباشرة. افتح الملف من تطبيق «الملفات» بعد التأكد من مصدره.",
                "For your safety ZERO does not install APKs directly. Open it from the Files app after verifying the source.")); return
        }
        try {
            val mime = item.mime.ifBlank { URLConnection.guessContentTypeFromName(item.fileName) ?: "*/*" }
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(item.uri), mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { toast(tr("لا يوجد تطبيق لفتح هذا الملف", "No app can open this file")) }
    }

    /** تنزيل PDF إلى الكاش لعرضه داخل التطبيق */
    suspend fun fetchTemp(r: DlRequest): File? = withContext(Dispatchers.IO) {
        try {
            val f = File(app.cacheDir, "pdf").apply { mkdirs() }.let { File(it, "view_${System.currentTimeMillis()}.pdf") }
            val rb = Request.Builder().url(r.url).header("User-Agent", r.ua)
            if (!r.cookie.isNullOrBlank()) rb.header("Cookie", r.cookie)
            app.http.newCall(rb.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                resp.body!!.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
            f
        } catch (e: Exception) { null }
    }

    fun publish(ctx: Context, part: File, name: String, mime: String, category: String): String? {
        val p = app.prefs
        val sub = if (p.dlOrganize) category else ""
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "download" }
        val mt = mime.ifBlank { URLConnection.guessContentTypeFromName(safe) ?: "application/octet-stream" }
        if (p.dlTree.isNotBlank()) {
            try {
                var dir = DocumentFile.fromTreeUri(ctx, Uri.parse(p.dlTree))!!
                if (sub.isNotEmpty()) dir = dir.findFile(sub)?.takeIf { it.isDirectory } ?: dir.createDirectory(sub)!!
                val f = dir.createFile(mt, safe)!!
                ctx.contentResolver.openOutputStream(f.uri)!!.use { o -> part.inputStream().use { it.copyTo(o) } }
                return f.uri.toString()
            } catch (_: Exception) { /* نرجع للمسار الافتراضي */ }
        }
        val rel = "Download/ZERO Browser" + if (sub.isNotEmpty()) "/$sub" else ""
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safe); put(MediaStore.Downloads.MIME_TYPE, mt)
            put(MediaStore.Downloads.RELATIVE_PATH, rel); put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val res = ctx.contentResolver
        val uri = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return fallback(ctx, part, safe, sub)
        return try {
            res.openOutputStream(uri)!!.use { o -> part.inputStream().use { it.copyTo(o) } }
            v.clear(); v.put(MediaStore.Downloads.IS_PENDING, 0); res.update(uri, v, null, null)
            uri.toString()
        } catch (e: Exception) { try { res.delete(uri, null, null) } catch (_: Exception) {}; fallback(ctx, part, safe, sub) }
    }

    private fun fallback(ctx: Context, part: File, name: String, sub: String): String? = try {
        val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), sub).apply { mkdirs() }
        var dest = File(dir, name); var n = 1
        while (dest.exists()) { dest = File(dir, name.substringBeforeLast('.') + " ($n)." + name.substringAfterLast('.', "bin")); n++ }
        part.copyTo(dest)
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", dest).toString()
    } catch (e: Exception) { null }
}

class DownloadWorker(private val ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, MainActivity::class.java).putExtra("open", "downloads").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun progressNotif(item: DownloadItem, done: Long, total: Long): Notification =
        NotificationCompat.Builder(ctx, "downloads").setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(item.fileName)
            .setContentText(if (total > 0) "${Fmt.size(done)} / ${Fmt.size(total)}" else Fmt.size(done))
            .setProgress(if (total > 0) 100 else 0, if (total > 0) (done * 100 / total).toInt() else 0, total <= 0)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(openAppIntent()).build()

    private fun fg(item: DownloadItem, done: Long, total: Long) =
        ForegroundInfo(item.id.toInt() + 1000, progressNotif(item, done, total), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    private fun doneNotif(item: DownloadItem, ok: Boolean) {
        val n = NotificationCompat.Builder(ctx, "downloads_done").setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(item.fileName)
            .setContentText(if (ok) tr("اكتمل التنزيل", "Download complete") else tr("فشل التنزيل", "Download failed"))
            .setAutoCancel(true).setContentIntent(openAppIntent()).build()
        try { androidx.core.app.NotificationManagerCompat.from(ctx).notify(item.id.toInt() + 5000, n) } catch (_: SecurityException) {}
    }

    override suspend fun doWork(): Result {
        val app = ctx as ZeroApp; val dao = app.db.downloads()
        val id = inputData.getLong("id", -1)
        val item = dao.get(id) ?: return Result.failure()
        dao.setStatus(id, "RUNNING")
        try { setForeground(fg(item, item.done, item.total)) } catch (_: Exception) {}
        val part = File(ctx.cacheDir, "dl").apply { mkdirs() }.let { File(it, "$id.part") }
        return try {
            val ok = withContext(Dispatchers.IO) { transfer(app, item, part) }
            if (!ok) { dao.setStatus(id, "FAILED"); doneNotif(item, false); return Result.failure() }
            val cur = dao.get(id) ?: return Result.failure()
            val cat = Cat.of(cur.fileName)
            val uri = withContext(Dispatchers.IO) { Downloads.publish(ctx, part, cur.fileName, cur.mime, cat) }
            if (uri == null) { dao.setStatus(id, "FAILED"); doneNotif(item, false); return Result.failure() }
            part.delete(); dao.finish(id, uri, cat); Stats.download(); doneNotif(item, true)
            Result.success()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { if (dao.get(id)?.status == "RUNNING") dao.setStatus(id, "PAUSED") }
            throw e
        } catch (e: IOException) {
            if (runAttemptCount < 2) { dao.setStatus(id, "QUEUED"); Result.retry() }
            else { dao.setStatus(id, "FAILED"); doneNotif(item, false); Result.failure() }
        }
    }

    private suspend fun transfer(app: ZeroApp, item: DownloadItem, part: File): Boolean {
        val dao = app.db.downloads()
        var have = if (part.exists()) part.length() else 0L
        val rb = Request.Builder().url(item.url)
        if (item.ua.isNotBlank()) rb.header("User-Agent", item.ua)
        if (item.referer.isNotBlank()) rb.header("Referer", item.referer)
        if (item.cookie.isNotBlank()) rb.header("Cookie", item.cookie)
        if (have > 0) rb.header("Range", "bytes=$have-")
        app.http.newCall(rb.build()).execute().use { resp ->
            if (resp.code == 416) return true
            if (!resp.isSuccessful) return false
            val body = resp.body ?: return false
            val append = resp.code == 206 && have > 0
            if (!append) have = 0
            val len = body.contentLength()
            val total = if (len > 0) have + len else -1L
            dao.setTotal(item.id, total)
            var done = have; var lastT = System.currentTimeMillis(); var lastB = done
            FileOutputStream(part, append).use { out ->
                body.byteStream().use { inp ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        val now = System.currentTimeMillis()
                        if (now - lastT >= 700) {
                            val speed = (done - lastB) * 1000 / (now - lastT)
                            dao.progress(item.id, done, speed)
                            try { setForeground(fg(item, done, total)) } catch (_: Exception) {}
                            lastT = now; lastB = done
                        }
                    }
                }
            }
            dao.progress(item.id, done, 0)
            return true
        }
    }
}
