package org.crux.ui.screen.home

/** Where X's "Paid partnership" label leads, in every language and on every post that carries it. */
internal const val X_PAID_LABEL: String = "a[href*=\"/paid-partnerships-policy\"]"

/** What the author wrote and the card under it, in either client: a link to that page there is no label. */
private const val X_PAID_NOT_LABEL =
    "[id\$=\"-text\"],[id\$=\"-attachments\"],[dir=\"auto\"],[data-testid=\"tweetText\"],[data-testid=\"card.wrapper\"]"

/**
 * Posts X labels as a paid partnership in its new client.
 *
 * Read from the label on the page, not taken out of X's data: only the page says what must stay. The
 * person's own posts stay, and so does a post that asks them, as the brand, to confirm the
 * partnership: its label says after a dot who is being waited for, or has buttons beside it. While it
 * is not known who is signed in, every post stays, since any could be their own. A label in a quoted
 * post does not count, nor does a link the author wrote or shared; the opened post is never looked at,
 * and a post comes back at once when the switch is turned off.
 */
internal val X_NEXT_PAID_JS: String =
    """
    var xIsAnswered=function(label){
      var next=label.nextElementSibling;
      if(label.closest('$X_PAID_NOT_LABEL'))return false;
      if((label.textContent||'').indexOf('\u00b7')>=0)return false;
      return !(next&&next.querySelector('button')&&!next.querySelector('[data-engagement-action],[data-testid="reply"]'));
    };
    var xPaid=function(r){
      return xPosts(r).filter(function(p){
        return xIn(p,'$X_PAID_LABEL').some(xIsAnswered)&&!!xMe()&&xIdOf(p).by!==xMe();
      });
    };
    """.trimIndent()

/**
 * The same for the older client, in case its posts carry that link too (its label was in none of the
 * pages this was written from). There a quoted post is a `div[role="link"]`.
 */
private val X_PAID_OLD_JS =
    """
    document.querySelectorAll('article[data-testid="tweet"] $X_PAID_LABEL').forEach(function(l){
      var p=l.closest('article'),cell=p&&p.closest(cellSel);
      if(!cell||hiddenEls.has(cell)||l.closest('div[role="link"]')||p.getAttribute('tabindex')==='-1'||!xIsAnswered(l))return;
      var by=p.querySelector('[data-testid="User-Name"] a[href]');
      if(!by||!xMe()||xLinkPath(by).slice(1).toLowerCase()===xMe())return;
      if(hide(cell,true)){hiddenEls.add(cell);hiddenEls.add(p);}
    });
    """.trimIndent()

/** Posts X labels as a paid partnership: adverts an account posts itself. */
internal val X_PAID_PARTNERSHIP_RULE: TweakRule =
    TweakRule(js = X_PAID_OLD_JS, rowTest = "xWhole(r,xPaid(r))", rowJs = X_NEXT_PAID_JS)
