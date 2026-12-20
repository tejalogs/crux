package org.crux

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.net.toUri
import org.crux.ui.common.InternalDeeplinkToken
import org.crux.ui.route.DeeplinkRoute
import org.crux.ui.route.toUri
import org.crux.ui.screen.home.OpenLinkPlan
import org.crux.ui.screen.home.openInSystemBrowser
import org.crux.ui.screen.home.planOpenLink

/**
 * Receives links tapped or shared in other apps ("Open in Crux"). It has no screen: it decides
 * with [planOpenLink], hands a site link to [MainActivity] (which applies App Lock) or any other
 * link to the default browser, and finishes. The tap in the other app is the user's tap, so only
 * that one link is loaded; nothing else is fetched.
 */
class OpenLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = intent
        val plan =
            planOpenLink(
                action = incoming?.action,
                dataString = incoming?.dataString,
                extraText = incoming?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            )
        when (plan) {
            is OpenLinkPlan.OpenInCrux -> openInCrux(plan.link)
            is OpenLinkPlan.OpenInBrowser -> openInSystemBrowser(this, plan.url)
            OpenLinkPlan.Rejected -> Toast.makeText(this, R.string.unable_to_open_link, Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    private fun openInCrux(link: String) {
        // Stamped as Crux's own intent so MainActivity accepts the OpenLinkDirectly route.
        val intent =
            InternalDeeplinkToken.stamp(
                Intent(Intent.ACTION_VIEW, DeeplinkRoute.OpenLinkDirectly(link).toUri().toUri())
                    .setClass(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.unable_to_open_link, Toast.LENGTH_SHORT).show()
        }
    }
}
