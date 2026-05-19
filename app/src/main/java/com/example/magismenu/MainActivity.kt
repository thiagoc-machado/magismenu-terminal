package com.example.magismenu

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.magismenu.ui.theme.MagismenuTheme
import java.util.Locale

private const val KIOSK_PREFS = "kiosk_prefs"
private const val KEY_EXIT_PIN = "exit_pin"
private const val ALLOWED_HOST = "magismenu.com"
private const val PAIR_URL = "https://magismenu.com/pair"
private const val PIN_LENGTH = 6
private const val RAPID_TAP_COUNT = 10
private const val RAPID_TAP_TIMEOUT_MS = 350L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MagismenuTheme {
                KioskScreen()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        enableKioskMode()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun enableKioskMode() {
        runCatching { startLockTask() }
    }
}

private class KioskFrameLayout(context: Context) : FrameLayout(context) {
    private var tapCount = 0
    private var lastTapAt = 0L

    var onRapidTapSequence: (() -> Unit)? = null

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_UP) {
            val now = SystemClock.elapsedRealtime()
            tapCount = if (now - lastTapAt <= RAPID_TAP_TIMEOUT_MS) {
                tapCount + 1
            } else {
                1
            }
            lastTapAt = now

            if (tapCount >= RAPID_TAP_COUNT) {
                tapCount = 0
                onRapidTapSequence?.invoke()
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KioskScreen() {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val preferences = remember { context.getSharedPreferences(KIOSK_PREFS, Context.MODE_PRIVATE) }
    val webViewState = remember { mutableStateOf<WebView?>(null) }
    var exitDialogVisible by remember { mutableStateOf(false) }
    var pinValue by remember { mutableStateOf("") }
    var pinConfirmation by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    val openExitDialog = {
        pinValue = ""
        pinConfirmation = ""
        pinError = null
        exitDialogVisible = true
    }

    BackHandler(enabled = exitDialogVisible) {
        exitDialogVisible = false
    }

    BackHandler(enabled = !exitDialogVisible) {
        val webView = webViewState.value
        if (webView?.canGoBack() == true) {
            webView.goBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewState.value?.destroy()
            webViewState.value = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                val container = KioskFrameLayout(viewContext).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                    onRapidTapSequence = openExitDialog
                }

                val webView = WebView(viewContext).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )

                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = false
                    settings.displayZoomControls = false
                    settings.setSupportZoom(false)
                    settings.setSupportMultipleWindows(false)
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode =
                        android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW

                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            return handleNavigation(view, request?.url)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            url: String?,
                        ): Boolean {
                            return handleNavigation(view, url?.let(Uri::parse))
                        }
                    }

                    webChromeClient = WebChromeClient()
                    loadUrl(PAIR_URL)
                }

                webViewState.value = webView
                container.addView(webView)
                container
            },
        )

        if (exitDialogVisible) {
            val storedPin = preferences.getString(KEY_EXIT_PIN, null).orEmpty()
            val isSetupMode = storedPin.isBlank()

            AlertDialog(
                onDismissRequest = { exitDialogVisible = false },
                title = {
                    Text(
                        text = if (isSetupMode) {
                            "Cadastrar PIN"
                        } else {
                            "Sair do modo totem"
                        },
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (isSetupMode) {
                            OutlinedTextField(
                                value = pinValue,
                                onValueChange = {
                                    pinValue = filterPinInput(it)
                                    pinError = null
                                },
                                singleLine = true,
                                label = { Text(text = "Novo PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Next,
                                ),
                            )
                            OutlinedTextField(
                                value = pinConfirmation,
                                onValueChange = {
                                    pinConfirmation = filterPinInput(it)
                                    pinError = null
                                },
                                singleLine = true,
                                label = { Text(text = "Confirmar PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done,
                                ),
                            )
                        } else {
                            OutlinedTextField(
                                value = pinValue,
                                onValueChange = {
                                    pinValue = filterPinInput(it)
                                    pinError = null
                                },
                                singleLine = true,
                                label = { Text(text = "PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done,
                                ),
                            )
                        }

                        pinError?.let { error ->
                            Text(text = error)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val pin = pinValue
                            if (!isValidPin(pin)) {
                                pinError = "Use exatamente 6 digitos."
                                return@Button
                            }

                            if (isSetupMode) {
                                if (pin != pinConfirmation) {
                                    pinError = "Os PINs nao conferem."
                                    return@Button
                                }
                                preferences.edit().putString(KEY_EXIT_PIN, pin).apply()
                                exitDialogVisible = false
                                return@Button
                            }

                            if (pin == storedPin) {
                                runCatching {
                                    activity?.stopLockTask()
                                }
                                activity?.finish()
                            } else {
                                pinError = "PIN incorreto."
                            }
                        },
                    ) {
                        Text(
                            text = if (isSetupMode) {
                                "Salvar"
                            } else {
                                "Sair"
                            },
                        )
                    }
                },
                dismissButton = {
                    Button(
                        onClick = { exitDialogVisible = false },
                    ) {
                        Text(text = "Cancelar")
                    }
                },
            )
        }
    }
}

private fun handleNavigation(view: WebView?, uri: Uri?): Boolean {
    val targetUri = uri ?: return false
    val host = targetUri.host?.lowercase(Locale.US)

    return if (host == ALLOWED_HOST || host?.endsWith(".$ALLOWED_HOST") == true) {
        when (targetUri.scheme?.lowercase(Locale.US)) {
            "https" -> false
            "http" -> {
                view?.loadUrl(targetUri.buildUpon().scheme("https").build().toString())
                true
            }
            else -> {
                view?.loadUrl(PAIR_URL)
                true
            }
        }
    } else {
        view?.loadUrl(PAIR_URL)
        true
    }
}

private fun filterPinInput(value: String): String {
    return value.filter(Char::isDigit).take(PIN_LENGTH)
}

private fun isValidPin(value: String): Boolean {
    return value.length == PIN_LENGTH && value.all(Char::isDigit)
}
