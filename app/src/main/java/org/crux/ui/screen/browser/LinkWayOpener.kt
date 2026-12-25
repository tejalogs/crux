package org.crux.ui.screen.browser

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Browser
import android.util.Log
import androidx.core.net.toUri
import org.crux.ui.common.InternalDeeplinkToken
import org.crux.ui.route.DeeplinkRoute
import org.crux.ui.route.toUri

/** Android's own "which app?" question. It is no app that claims a link. */
private const val SYSTEM_PICKER_PACKAGE = "android"

/** An address no app claims for itself, so whatever opens it is a browser. */
private const val ANY_PAGE = "https://example.com/"

/** Tries the [ways] in order until one opens, and says whether one did. Main thread or any other. */
internal fun openFirstWay(
    context: Context,
    ways: List<LinkWay>,
): Boolean = ways.any { way -> open(context, way) }

private fun open(
    context: Context,
    way: LinkWay,
): Boolean =
    when (way) {
        is LinkWay.SiteScreen -> openInCrux(context, DeeplinkRoute.OpenLinkDirectly(way.link))
        is LinkWay.Reader -> openInCrux(context, DeeplinkRoute.Rss.Detail(url = way.url))
        is LinkWay.ClaimingApp -> openInClaimingApp(context, way.url)
        is LinkWay.Phone -> openOnPhone(context, way.url)
        is LinkWay.CruxBrowser ->
            if (secureAddress(way.url) == null) openOnPhone(context, way.url) else openInCrux(context, DeeplinkRoute.Browser(way.url))
    }

/** Stamped, because the app's own links only count when they come from the app itself. */
private fun openInCrux(
    context: Context,
    route: DeeplinkRoute,
): Boolean =
    startOutside(
        context,
        InternalDeeplinkToken.stamp(
            Intent(Intent.ACTION_VIEW, route.toUri().toUri()).setPackage(context.packageName),
        ),
    )

private fun openOnPhone(
    context: Context,
    url: String,
): Boolean = startOutside(context, viewPage(context, url))

/**
 * The app that claims [url] for itself, if there is exactly one: never a browser, never a question
 * which app to use. Android 11 and newer answer that with two flags and refuse to start anything
 * else; before that the app has to be found first.
 */
private fun openInClaimingApp(
    context: Context,
    url: String,
): Boolean {
    val view = viewPage(context, url).addCategory(Intent.CATEGORY_BROWSABLE)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        return startOutside(context, view.addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER or Intent.FLAG_ACTIVITY_REQUIRE_DEFAULT))
    }
    val claiming = claimingPackage(context, view) ?: return false
    return startOutside(context, view.setPackage(claiming))
}

private fun claimingPackage(
    context: Context,
    view: Intent,
): String? =
    runCatching {
        val packages = context.packageManager
        val handler = packages.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        val anyPage = Intent(Intent.ACTION_VIEW, ANY_PAGE.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        val browsers = packages.queryIntentActivities(anyPage, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }
        handler?.takeUnless { it == SYSTEM_PICKER_PACKAGE || it == context.packageName || it in browsers }
    }.getOrNull()

private fun viewPage(
    context: Context,
    url: String,
): Intent = Intent(Intent.ACTION_VIEW, url.toUri()).putExtra(Browser.EXTRA_APPLICATION_ID, context.packageName)

/**
 * Starts another app. False when there is none, it does not let itself be started, or the link is too
 * long for Android to pass on: pages write these links, and none may end the app.
 */
internal fun startOutside(
    context: Context,
    intent: Intent,
): Boolean =
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (
        @Suppress("TooGenericExceptionCaught") e: RuntimeException,
    ) {
        Log.w("LinkWayOpener", "a link could not be handed on", e)
        false
    }
