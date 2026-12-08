package com.zerodev.zerobrowser

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.zerodev.zerobrowser.ui.Nav
import com.zerodev.zerobrowser.ui.Root

class MainActivity : AppCompatActivity() {
    private val app get() = application as ZeroApp
    private var pendingPerm: ((Boolean) -> Unit)? = null
    private var pendingAll = true

    val fileChooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val cb = app.tabs.fileCallback; app.tabs.fileCallback = null
        cb?.onReceiveValue(android.webkit.WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
    }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { m ->
        val cb = pendingPerm; pendingPerm = null
        cb?.invoke(if (pendingAll) m.values.all { it } else m.values.any { it })
    }

    fun requestPerms(perms: Array<String>, all: Boolean, cb: (Boolean) -> Unit) {
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) { cb(true); return }
        if (!all && missing.size < perms.size) { cb(true); return }
        pendingPerm = cb; pendingAll = all
        permLauncher.launch(missing.toTypedArray())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.tabs.activity = this
        app.tabs.restoreSession()
        handleIntent(intent)
        setContent { Root(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent); handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        val tm = app.tabs
        when (i.action) {
            Intent.ACTION_VIEW -> i.dataString?.let { tm.newTab(it) }
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { tm.newTab(it) }
            Intent.ACTION_WEB_SEARCH -> i.getStringExtra("query")?.let { tm.newTab(it) }
        }
        if (i.getStringExtra("open") == "downloads") Nav.go("downloads")
    }

    override fun onResume() { super.onResume(); app.tabs.activity = this; app.tabs.onResume() }
    override fun onPause() { app.tabs.onPause(); super.onPause() }
    override fun onDestroy() {
        if (isFinishing) {
            app.tabs.saveSession()
            app.tabs.detachActivity()
            if (app.prefs.clearOnExit) app.clearAll()
            if (app.tabs.activity === this) app.tabs.activity = null
        }
        super.onDestroy()
    }
}
