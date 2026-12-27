package org.crux.ui.screen.home

/**
 * List rules Crux never takes, whatever a list says.
 *
 * Most rules on the public lists are written for people who are not signed in, and by people who can
 * undo a mistake within the hour. Here they run on a signed-in account, where a hidden warning or
 * message costs more than a visible advert. So a rule is refused when it could reach one of these, or
 * when nothing in it says what it is looking for. When in doubt something stays visible.
 */
internal fun isRefusedListRule(
    rule: String,
    site: LiveWebSite,
): Boolean {
    val names = withoutTextArguments(rule)
    val readsText = names != rule
    val parts = selectorParts(names)
    return reachesProtected(names, readsText) ||
        APP_SHOP_ANYWHERE.containsMatchIn(rule) ||
        SITE_VETOES[site]?.invoke(rule) == true ||
        parts.any { part ->
            GENERIC_NAME.matches(part) || isPageFrame(part) || (!readsText && !namesWhatItHides(part, site)) ||
                // The text a rule reads belongs to its one selector.
                (hidesDialog(part) && !SELLS_SOMETHING.containsMatchIn(if (parts.size == 1) rule else part))
        }
}

/**
 * Sign-in and security, consent and warnings, age checks, whatever a person is typing into or posting
 * with, and notifications, where a site says what happened to the account.
 */
private val PROTECTED_WORDS =
    Regex(
        "log[-_]?in|sign[-_]?in|passw|passkey|credential|captcha|challenge|checkpoint|two[-_]?factor|security|" +
            "consent|cookie|gdpr|suspend|restrict|appeal|warning|account[-_]?(?:notice|status|alert)|verif(?:y|ication)|" +
            "nsfw|sensitive|age[-_]?(?:gate|check|verif)|over[-_]?18|" +
            "textarea|contenteditable|textbox|compose|share-box|tweet_?button|newtweet|(?:create|new)[-_ ]?post|" +
            "auth[-_]?(?:wall|flow|entication)|/i/flow|forbidden|spoiler|(?:global|faceplate)-alert|" +
            "notif|(?<![a-z])nt-card|/accounts/activity",
        RegexOption.IGNORE_CASE,
    )

/** Google's floating "Sign in as ..." bubble is an advert for signing in, not a sign-in form. */
private const val GOOGLE_SIGN_IN_BUBBLE = "credential_picker"

/** Conversations. A rule that reads an ad's own label inside them may stay; any other may not. */
private val MESSAGE_WORDS =
    Regex(
        "(?<![a-z])msg-|messag|conversation|inbox|/direct|aria-label[*^$~|]?=[\"']?direct\\b|(?<!snap)chat|" +
            // X's "DMDrawer", "DmScrollerContainer" and "sendDMFromProfile".
            "(?-i:(?<![A-Za-z])[Dd][Mm](?=[A-Z_-])|(?<=[a-z])DM(?=[A-Z]))",
        RegexOption.IGNORE_CASE,
    )

private val FORM_FIELD = Regex("(?<![\\w.#:-])(?:form|input|select)(?![\\w-])")

private fun reachesProtected(
    names: String,
    readsText: Boolean,
): Boolean {
    val checked = names.replace(GOOGLE_SIGN_IN_BUBBLE, "")
    return PROTECTED_WORDS.containsMatchIn(checked) ||
        FORM_FIELD.containsMatchIn(checked) ||
        (!readsText && MESSAGE_WORDS.containsMatchIn(checked))
}

/** A box over the page asks something: "Delete post?", "Your account ...". `bg-modal` is only a colour. */
private val DIALOG = Regex("(?<!bg-)(?:dialog|modal|sheet)", RegexOption.IGNORE_CASE)

/** What makes such a box an advert: the word itself, or a link to an app shop. */
private val SELLS_SOMETHING =
    Regex(
        "(?<![a-z])ads?(?![a-z])|advert|sponsor|promo|upsell|get[-_]?app|applink|app\\.link|play\\.google|apps\\.apple|itunes\\.apple",
        RegexOption.IGNORE_CASE,
    )

/** True when the element [part] ends on is a dialog or holds one, or when it climbs up from inside one. */
private fun hidesDialog(part: String): Boolean = DIALOG.containsMatchIn(if (UPWARD in part) part else selectorSubject(part))

/**
 * An app shop's address found anywhere in a link. The sites put the whole address of what people link to
 * inside their own (`l.instagram.com/?u=...play.google.com...`), so this also finds a link somebody shared.
 * A prompt of the site's own starts with the address, and a rule may say so with `^=`.
 */
private val APP_SHOP_ANYWHERE = Regex("\\[href\\*=[\"']?[^\"'\\]]*(?:play\\.google|apps\\.apple|itunes\\.apple)", RegexOption.IGNORE_CASE)

/** One everyday class name on its own, such as LinkedIn's `.overlay` and `.promo`. */
private val GENERIC_NAME =
    Regex(
        "^[a-z]*\\.(?:overlay|promo|modal|popup|dialog|banner|backdrop|sheet|notice|alert|toast|card|content|container)$",
        RegexOption.IGNORE_CASE,
    )

/** The page, its main column, its feed, or the box all dialogs are drawn in. */
private val PAGE_FRAME =
    Regex(
        "^(?:main|body|html|shreddit-app|shreddit-feed)(?![\\w-])|\\[role=[\"']?(?:main|feed)|" +
            "\\[data-testid=[\"']?(?:primaryColumn|mainFeed)|" +
            "#(?:react-root|layers|main-content|AppRouter-main-content|subgrid-container)(?![\\w-])|" +
            "\\.(?:sidebar-grid|scaffold-layout__main|feed-container|core-rail)(?![\\w-])",
        RegexOption.IGNORE_CASE,
    )
private const val UPWARD = ":upward("

/** True when the element a part ends on, or the one an `:upward(...)` climbs to, is a page frame. */
private fun isPageFrame(part: String): Boolean {
    val climbsTo = part.split(UPWARD).drop(1).map { it.substringBeforeLast(')') }
    val subject = selectorSubject(part.substringBefore(UPWARD))
    // What a :has() looks for inside the element is not the element.
    return (climbsTo.map(::selectorSubject) + subject).any { PAGE_FRAME.containsMatchIn(it.substringBefore(":has(")) }
}

private val REDDIT_GATES =
    Regex("xpromo|blocking|barrier|mature|quarantin|interstitial|blurred|experience-tree|scroll-", RegexOption.IGNORE_CASE)

/** The small "Get app" button in Reddit's top bar, the one xpromo name that is only ever that. */
private const val REDDIT_TOP_BAR_BUTTON = "xpromo-top-button"
private val REDDIT_ANY_LOADER = Regex("shreddit-async-loader$")

/** The arrow icon X draws on an ad and on a paid partnership alike. */
private const val X_AD_ICON = "10H8.996V8h7v7z"
private val X_POST = Regex("\\barticle\\b|\"tweet\"|cellInnerDiv")

/** The Premium and verification links of X_PREMIUM_LINK_SELECTOR, as they appear in a selector. */
private val X_PREMIUM_MARKERS =
    listOf("/i/premium", "premium_sign_up", "/i/verified", "/verified-orgs-signup", "Get Premium", "premium-signup-tab")

/**
 * What Crux decides itself, site by site:
 * - X: anything keyed on an impression pixel. X removes and re-adds those while an ad is on screen,
 *   so such a rule flips the cell and makes the feed jump (see [X_PROMOTED_CELL]). A whole post is
 *   never hidden for the ad icon alone. A Premium link can be the action of a limit or payment
 *   notice, so Crux's own Premium switch handles those, never a list.
 * - Reddit: the 18+ gate, which stays until "Show NSFW without the app prompt" is turned on. Reddit
 *   builds it, its notices about closed communities and its app prompts out of the same few parts, so
 *   every name of theirs is refused; Crux's own rules tell them apart.
 * - LinkedIn: `aria-label*="Promo"`, which also matches people named Promod or Promise, and
 *   text rules on the whole message list, which hide every conversation for one sponsored one.
 */
private val SITE_VETOES: Map<LiveWebSite, (String) -> Boolean> =
    mapOf(
        LiveWebSite.X to { rule ->
            rule.contains("impression-pixel") ||
                (rule.contains(X_AD_ICON) && X_POST.containsMatchIn(rule)) ||
                X_PREMIUM_MARKERS.any { rule.contains(it) }
        },
        LiveWebSite.Reddit to { rule ->
            (rule != REDDIT_TOP_BAR_BUTTON && REDDIT_GATES.containsMatchIn(rule)) || REDDIT_ANY_LOADER.containsMatchIn(rule)
        },
        LiveWebSite.LinkedIn to { rule ->
            rule.contains("aria-label*=\"Promo\"]") ||
                (rule.startsWith(".msg-overlay-list-bubble__conversations-list") && withoutTextArguments(rule) != rule)
        },
    )
