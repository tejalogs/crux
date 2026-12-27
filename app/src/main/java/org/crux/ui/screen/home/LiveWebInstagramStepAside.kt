package org.crux.ui.screen.home

/**
 * In the page: [instagramNeedsAnAnswer]'s twin, run with every scan. While Instagram asks the person
 * something (a notice about the account, a check, a consent), the engine treats the page as it treats
 * signing in, and every rule that hides something is taken off, so nothing on the page is missing or
 * held back.
 */
internal val INSTAGRAM_STEP_ASIDE_JS: String =
    """
    if(!keep.igAnswerRx){
      keep.igAnswerRx=new RegExp('$INSTAGRAM_ANSWER_PATH_PATTERN','i');
      authRx=new RegExp(authRx.source+'|'+keep.igAnswerRx.source,'i');
    }
    var igAsked=keep.igAnswerRx.test(location.pathname||'');
    if(styleEl&&styleEl.disabled!==igAsked)styleEl.disabled=igAsked;
    """.trimIndent()
