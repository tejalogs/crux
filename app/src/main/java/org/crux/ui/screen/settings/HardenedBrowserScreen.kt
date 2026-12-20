package org.crux.ui.screen.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup.LayoutParams
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerClient
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.kevinnzou.web.AccompanistWebViewClient
import com.kevinnzou.web.WebView
import com.kevinnzou.web.rememberWebViewState
import org.crux.R
import org.crux.data.privacy.UBlockLiteFilter
import org.crux.ui.component.BackButton
import org.crux.ui.component.CruxLargeFlexibleTopAppBar
import org.crux.ui.component.CruxScaffold
import org.crux.ui.lock.AppLock
import org.crux.ui.screen.home.LiveWebPrivacyStore
import org.crux.ui.screen.home.LiveWebPrivateScreens
import org.crux.ui.screen.home.WebSessionLifecycleSuspender
import org.crux.ui.screen.home.blockedTrackerResponse
import org.crux.ui.screen.home.configureWebViewHeadersAndDarkening
import org.crux.ui.screen.home.createThemeSafeWebView
import org.crux.ui.screen.home.openInSystemBrowser
import org.crux.ui.screen.home.pinchZoomViewportScript
import org.crux.ui.screen.home.tabNeedsSecureWindow
import org.crux.ui.screen.instagram.LockAwareWebChromeClient
import java.net.URI
import java.util.concurrent.atomic.AtomicInteger

private const val HARDENED_BROWSER_PROFILE = "HardenedBrowser"
private val HARDENED_SAFE_EXTERNAL_SCHEMES = setOf("mailto", "tel", "sms")

/**
 * Deletes the Hardened Browser profile's cookies and web storage. Runs when the screen opens as
 * well as when it closes, because a process death while the screen is open skips onDispose and
 * would otherwise carry the old session into the next visit. [onDone] runs once the cookies are
 * gone (or at once if the profile could not be reached).
 */
private fun wipeHardenedBrowserProfile(onDone: () -> Unit = {}) {
    val started =
        runCatching {
            val profile = ProfileStore.getInstance().getOrCreateProfile(HARDENED_BROWSER_PROFILE)
            profile.webStorage.deleteAllData()
            profile.cookieManager.removeAllCookies {
                profile.cookieManager.flush()
                onDone()
            }
        }.isSuccess
    if (!started) onDone()
}

/**
 * With JavaScript on, the profile's service workers make their own requests, which bypass the
 * page-level filter and carry Crux's package name in X-Requested-With. Filter them with the same
 * list and turn the header off, as the site profiles do.
 */
@SuppressLint("RestrictedApi")
private fun installHardenedServiceWorkerCoverage(uBlockLite: UBlockLiteFilter) {
    runCatching {
        val controller =
            ProfileStore.getInstance().getOrCreateProfile(HARDENED_BROWSER_PROFILE).serviceWorkerController
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            runCatching {
                androidx.webkit.internal
                    .ServiceWorkerWebSettingsImpl(controller.serviceWorkerWebSettings)
                    .setRequestedWithHeaderOriginAllowList(emptySet())
            }
        }
        controller.setServiceWorkerClient(
            object : ServiceWorkerClient() {
                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? =
                    if (uBlockLite.shouldBlock(request.url?.host)) blockedTrackerResponse() else null
            },
        )
    }
}

internal fun normalizeHardenedBrowserInput(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.code < 0x20 }) return null
    val candidate =
        when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substringAfter("://")
            trimmed.contains("://") -> return null
            else -> "https://$trimmed"
        }
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return null
    return candidate
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HardenedBrowserScreen(onBack: () -> Unit) {
    // Without separate WebView profiles this browser would share the signed-in sites' cookie jar,
    // so it is not offered at all rather than pretending to be isolated.
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        HardenedBrowserUnavailable(onBack = onBack)
        return
    }
    val context = LocalContext.current
    val uBlockLite = remember(context) { UBlockLiteFilter.get(context) }
    val blockedCounter = remember { AtomicInteger(0) }
    var blockedCount by remember { mutableIntStateOf(0) }
    val inputUrlState = remember { mutableStateOf("") }
    val currentUrlState = remember { mutableStateOf("") }
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    // Set when the page's renderer died: nothing reloads until the person taps Reload.
    var rendererStopped by remember { mutableStateOf(false) }
    // The page to open again after that tap, and the dead view to destroy once it is off screen.
    var reopenAfterTap by remember { mutableStateOf<String?>(null) }
    val deadWebView = remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    // The WebView is created only after leftovers from an earlier session are wiped.
    var profileWiped by remember { mutableStateOf(false) }
    // Pause page script while App Lock covers the app.
    WebSessionLifecycleSuspender(webView = webViewRef.value, isVisible = AppLock.isUnlocked)
    BackHandler(enabled = canGoBack) {
        webViewRef.value?.goBack()
    }
    LaunchedEffect(Unit) {
        wipeHardenedBrowserProfile { profileWiped = true }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef.value?.apply {
                    clearCache(true)
                    clearHistory()
                    clearFormData()
                }
            }
            wipeHardenedBrowserProfile()
        }
    }
    // Recents and screenshots: this is not a "site view", so PrivateScreenGuard skips it.
    LaunchedEffect(Unit) { LiveWebPrivateScreens.markWebContentShown() }
    // FLAG_SECURE: same rules as site tabs. The Secure window setting is applied app-wide by
    // MainActivity; this adds protection only on message and sign-in pages.
    val needsSecure = hardenedBrowserNeedsSecureWindow(currentUrlState.value)
    DisposableEffect(needsSecure) {
        val owner = Any()
        LiveWebPrivateScreens.update(owner, needsSecure)
        onDispose { LiveWebPrivateScreens.update(owner, false) }
    }
    val webViewState = rememberWebViewState("")

    val load = { target: String ->
        val normalized = normalizeHardenedBrowserInput(target)
        if (normalized != null) {
            inputUrlState.value = normalized
            webViewRef.value?.loadUrl(normalized)
        }
    }

    CruxScaffold(
        topBar = {
            CruxLargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(id = R.string.settings_hardened_browser_title))
                },
                navigationIcon = {
                    BackButton(onBack)
                },
                scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(),
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(it)
                    .imePadding()
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputUrlState.value,
                    onValueChange = { inputUrlState.value = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { load(inputUrlState.value) }),
                    label = {
                        Text(text = stringResource(id = R.string.settings_hardened_browser_url))
                    },
                )
                Button(
                    onClick = {
                        load(inputUrlState.value)
                    },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(text = stringResource(id = R.string.browser_go))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        webViewRef.value?.goBack()
                    },
                ) {
                    Text(text = stringResource(id = R.string.browser_back))
                }
                TextButton(
                    onClick = {
                        webViewRef.value?.reload()
                    },
                ) {
                    Text(text = stringResource(id = R.string.browser_reload))
                }
                TextButton(
                    onClick = {
                        currentUrlState.value.takeIf { it.isNotEmpty() }?.let { openInSystemBrowser(context, it) }
                    },
                ) {
                    Text(text = stringResource(id = R.string.browser_open_external))
                }
                if (blockedCount > 0) {
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    ) {
                        Text(
                            text = "$blockedCount blocked",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            val webBackgroundColor = MaterialTheme.colorScheme.background.toArgb()
            // After the Reload tap a new view is built; open the page that was showing, once.
            LaunchedEffect(webViewRef.value) {
                val view = webViewRef.value ?: return@LaunchedEffect
                val url = reopenAfterTap ?: return@LaunchedEffect
                reopenAfterTap = null
                // Posted so it runs after the library's own first load of its empty start state.
                view.post { view.loadUrl(url) }
            }
            LaunchedEffect(webViewRef.value, webBackgroundColor) {
                webViewRef.value?.setBackgroundColor(webBackgroundColor)
            }
            // The library sets its own clients right after onCreated, so ours go in as parameters;
            // a client assigned inside onCreated would be silently replaced.
            val webViewClient =
                remember(uBlockLite) {
                    object : AccompanistWebViewClient() {
                        // Without this Android ends the whole app when the renderer dies. The view
                        // can't be reused, so drop it and wait for a tap instead of reloading.
                        override fun onRenderProcessGone(
                            view: WebView,
                            detail: RenderProcessGoneDetail,
                        ): Boolean {
                            // The HTTP cache lives in the browser process, so it can still be wiped,
                            // which onDispose can't do once the reference below is gone.
                            runCatching { view.clearCache(true) }
                            if (webViewRef.value === view) webViewRef.value = null
                            deadWebView.value = view
                            reopenAfterTap = currentUrlState.value.takeIf { it.isNotEmpty() }
                            canGoBack = false
                            rendererStopped = true
                            return true
                        }

                        override fun shouldInterceptRequest(
                            view: WebView,
                            request: WebResourceRequest,
                        ): WebResourceResponse? {
                            if (!request.isForMainFrame && uBlockLite.shouldBlock(request.url.host)) {
                                val next = blockedCounter.incrementAndGet()
                                view.post { blockedCount = next }
                                return blockedTrackerResponse()
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            if (!request.isForMainFrame) return false
                            val target = request.url.toString()
                            val scheme = request.url.scheme?.lowercase()
                            return when {
                                scheme == "https" -> false

                                scheme == "http" -> {
                                    val upgraded = "https://" + target.substringAfter("://")
                                    view.post { view.loadUrl(upgraded) }
                                    true
                                }

                                scheme in HARDENED_SAFE_EXTERNAL_SCHEMES && request.hasGesture() -> {
                                    runCatching {
                                        view.context.startActivity(
                                            Intent(Intent.ACTION_VIEW, target.toUri())
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                    true
                                }

                                else -> true
                            }
                        }

                        override fun onPageStarted(
                            view: WebView,
                            url: String?,
                            favicon: Bitmap?,
                        ) {
                            super.onPageStarted(view, url, favicon)
                            currentUrlState.value = url ?: ""
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView,
                            url: String?,
                            isReload: Boolean,
                        ) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            currentUrlState.value = url ?: ""
                        }

                        override fun onPageFinished(
                            view: WebView,
                            url: String?,
                        ) {
                            super.onPageFinished(view, url)
                            currentUrlState.value = url ?: ""
                            canGoBack = view.canGoBack()
                        }
                    }
                }
            val chromeClient =
                remember {
                    object : LockAwareWebChromeClient() {
                        override fun onGeolocationPermissionsShowPrompt(
                            origin: String?,
                            callback: GeolocationPermissions.Callback?,
                        ) {
                            callback?.invoke(origin, false, false)
                        }

                        override fun onPermissionRequest(request: PermissionRequest) {
                            request.deny()
                        }

                        override fun onShowFileChooser(
                            view: WebView,
                            filePathCallback: ValueCallback<Array<Uri>>,
                            fileChooserParams: FileChooserParams,
                        ): Boolean = false
                    }
                }
            if (rendererStopped) {
                // The dead view has left the screen by now; free it.
                LaunchedEffect(Unit) {
                    deadWebView.value?.let { dead -> runCatching { dead.destroy() } }
                    deadWebView.value = null
                }
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(id = R.string.hardened_browser_renderer_stopped),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { rendererStopped = false }) {
                        Text(text = stringResource(id = R.string.browser_reload))
                    }
                }
            } else if (profileWiped) {
                WebView(
                    webViewState,
                    FrameLayout.LayoutParams(
                        LayoutParams.MATCH_PARENT,
                        LayoutParams.MATCH_PARENT,
                    ),
                    modifier = Modifier.fillMaxSize(),
                    client = webViewClient,
                    chromeClient = chromeClient,
                    // Incognito keyboard, content-capture exclusion and the night-mode fix, like every
                    // other Crux WebView. onCreated still runs before anything loads.
                    factory = { viewContext -> createThemeSafeWebView(viewContext) },
                    onCreated = { view: WebView ->
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                            ProfileStore.getInstance().getOrCreateProfile(HARDENED_BROWSER_PROFILE)
                            WebViewCompat.setProfile(view, HARDENED_BROWSER_PROFILE)
                        }
                        // The HTTP cache is not reachable through the profile; clear it once the
                        // WebView is bound to the profile, before anything loads.
                        runCatching { view.clearCache(true) }
                        view.setBackgroundColor(webBackgroundColor)
                        webViewRef.value = view
                        with(view.settings) {
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            allowFileAccess = false
                            allowContentAccess = false
                            setGeolocationEnabled(false)
                            @Suppress("DEPRECATION")
                            setAllowFileAccessFromFileURLs(false)
                            @Suppress("DEPRECATION")
                            setAllowUniversalAccessFromFileURLs(false)
                            // Pages need script and DOM storage to render, and the uBlock cosmetic
                            // script below only runs with JavaScript on. Storage is wiped on open and close.
                            @Suppress("SetJavaScriptEnabled")
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            javaScriptCanOpenWindowsAutomatically = false
                            // A general browser: pinch-zoom like any browser; no feed or dock gestures here.
                            builtInZoomControls = true
                            displayZoomControls = false
                            @Suppress("DEPRECATION")
                            saveFormData = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                safeBrowsingEnabled = true
                            }
                        }
                        configureWebViewHeadersAndDarkening(view.settings)
                        installHardenedServiceWorkerCoverage(uBlockLite)
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                            WebViewCompat.addDocumentStartJavaScript(view, UBlockLiteFilter.COSMETIC_SCRIPT, setOf("*"))
                            if (LiveWebPrivacyStore.get(context).settings.value.allowPinchZoom) {
                                WebViewCompat.addDocumentStartJavaScript(view, pinchZoomViewportScript(), setOf("*"))
                            }
                        }
                        val cookieManager =
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                                ProfileStore.getInstance().getOrCreateProfile(HARDENED_BROWSER_PROFILE).cookieManager
                            } else {
                                CookieManager.getInstance()
                            }
                        cookieManager.setAcceptThirdPartyCookies(view, false)
                    },
                )
            }
        }
    }
}

@Composable
private fun HardenedBrowserUnavailable(onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    androidx.compose.foundation.layout.Box(
        modifier =
            androidx.compose.ui.Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(32.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.hardened_browser_unavailable),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            androidx.compose.material3.Button(onClick = { openInSystemBrowser(context, "https://duckduckgo.com") }) {
                Text(stringResource(R.string.hardened_browser_open_system))
            }
            androidx.compose.material3.TextButton(onClick = onBack) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    }
}

/** Hardened Browser follows the site-tab rule: secure window only on a private page. */
internal fun hardenedBrowserNeedsSecureWindow(url: String?): Boolean = tabNeedsSecureWindow(isVisible = true, url = url)
