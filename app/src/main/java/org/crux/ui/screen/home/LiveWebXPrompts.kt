package org.crux.ui.screen.home

private val X_GROK_ICON = xNextIcon("icon-logo-grok")

/**
 * X's own ways to Grok, in both clients. In a post or a message the newer client keeps the whole
 * address of a link to X, so one that starts with the path is never one a person wrote; and an answer
 * somebody shares, as a card say, stays wherever it is.
 */
internal const val X_GROK_LINK: String = "a[href^=\"/i/grok\"]:not([href*=\"/i/grok/share\"])"

/**
 * Grok and Premium in X's new client, outside the list. Buttons are known by Grok's own icon, so in
 * every language: "Explain this post" in a post's corner and the entries in its menu. A Premium link
 * goes by stylesheet only in the top bar, where no notice about the account ever is.
 */
internal val X_NEXT_GROK_CSS: List<String> =
    listOf(
        "header[data-page-header] a[href^=\"/i/premium_sign_up\"]",
        "article button:has($X_GROK_ICON)",
        "[data-slot=\"xds-menu-item\"]:has($X_GROK_ICON)",
    )

/**
 * A callout that sells Premium goes as a whole, not only its link. One that speaks of a limit, a
 * payment or a subscription stays, like every other notice about the account.
 */
internal val X_NEXT_CALLOUT_JS: String =
    """
    (function(){
      if(/^\/(settings|i\/premium|i\/verified|i\/monetization)(\/|_|$)/i.test(location.pathname||''))return;
      document.querySelectorAll('[data-slot="xds-callout"]').forEach(function(c){
        if(hiddenEls.has(c)||c.closest('article')||!c.querySelector('a[href*="/i/premium"]'))return;
        if(c.querySelector('input,form')||accountNotice.test(clean(c.textContent)))return;
        if(hide(c,false))hiddenEls.add(c);
      });
    })();
    """.trimIndent()

/**
 * The advert for X's app in the new client's account menu: a box beside the menu's own links, with
 * X's logo and a close button.
 */
internal val X_NEXT_APP_ADVERT: String =
    "[role=\"dialog\"]:has(a[href=\"/logout\"]) > div:has(button ${xNextIcon("icon-close-md").replace(",", ",button ")})" +
        ":has(${xNextIcon("icon-logo-x")}):not(:has(a[href=\"/logout\"],nav,input,form))"
