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
    return reachesProtected(names, readsText) ||
        SITE_VETOES[site]?.invoke(rule) == true ||
        selectorParts(names).any { part ->
            GENERIC_NAME.matches(part) || isPageFrame(part) || (!readsText && !namesWhatItHides(part, site))
        }
}

/** Sign-in and security, consent and warnings, age checks, and whatever a person is typing into. */
private val PROTECTED_WORDS =
    Regex(
        "log[-_]?in|sign[-_]?in|passw|passkey|credential|captcha|challenge|checkpoint|two[-_]?factor|security|" +
            "consent|cookie|gdpr|suspend|restrict|appeal|warning|account[-_]?(?:notice|status|alert)|verif(?:y|ication)|" +
            "nsfw|sensitive|age[-_]?(?:gate|check|verif)|over[-_]?18|" +
            "textarea|contenteditable|textbox|composer",
        RegexOption.IGNORE_CASE,
    )

/** Google's floating "Sign in as ..." bubble is an advert for signing in, not a sign-in form. */
private const val GOOGLE_SIGN_IN_BUBBLE = "credential_picker"

/** Conversations. A rule that reads an ad's own label inside them may stay; any other may not. */
private val MESSAGE_WORDS = Regex("(?<![a-z])msg-|messag|conversation|inbox|/direct", RegexOption.IGNORE_CASE)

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
