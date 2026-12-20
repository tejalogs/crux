package org.crux.ui.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.isSpecified
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode
import com.halilibo.richtext.ui.BlockQuote
import com.halilibo.richtext.ui.CodeBlock
import com.halilibo.richtext.ui.CodeBlockStyle
import com.halilibo.richtext.ui.FormattedList
import com.halilibo.richtext.ui.Heading
import com.halilibo.richtext.ui.ListType
import com.halilibo.richtext.ui.RichTextScope
import com.halilibo.richtext.ui.RichTextStyle
import com.halilibo.richtext.ui.material3.RichText
import com.halilibo.richtext.ui.string.RichTextString
import com.halilibo.richtext.ui.string.RichTextStringStyle
import com.halilibo.richtext.ui.string.Text
import com.halilibo.richtext.ui.string.withFormat
import kotlinx.collections.immutable.ImmutableMap
import org.crux.ui.render.resolvedHref
import org.crux.ui.render.resolvedSrc
import org.crux.ui.route.DeeplinkRoute
import org.crux.ui.route.toUri

private val lightLinkColor = Color(0xff0066cc)
private val darkLinkColor = Color(0xff99c3ff)

/**
 * Where an article `<a>` may send the reader, or null to render its text as plain text.
 * Article HTML comes from the feed or the web page, so it gets the same check as post text:
 * a crafted crux:// or flare-event:// link stays plain text instead of opening a privileged
 * in-app route.
 */
internal fun rssLinkDestination(element: Element): String? = element.resolvedHref()?.takeIf { DeeplinkRoute.isSafeFromContent(it) }

@Composable
fun RssRichText(
    element: Element,
    modifier: Modifier = Modifier,
    layoutDirection: LayoutDirection = LocalLayoutDirection.current,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    textStyle: TextStyle = LocalTextStyle.current,
    imageHeader: ImmutableMap<String, String>? = null,
) {
    val uriHandler = LocalUriHandler.current
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5
    val context =
        remember(element, isLightTheme, textStyle) {
            RenderContext(
                RichTextStyle(
                    paragraphSpacing = textStyle.fontSize.takeIf { it.isSpecified }?.times(0.8f),
                    stringStyle =
                        RichTextStringStyle(
                            linkStyle =
                                TextLinkStyles(
                                    textStyle
                                        .copy(
                                            color = if (isLightTheme) lightLinkColor else darkLinkColor,
                                            textDecoration = TextDecoration.None,
                                        ).toSpanStyle(),
                                ),
                        ),
                    codeBlockStyle =
                        CodeBlockStyle(
                            modifier =
                                Modifier
                                    .background(Color.LightGray.copy(alpha = .5f))
                                    .fillMaxWidth(),
                        ),
                ),
                overflow = overflow,
                softWrap = softWrap,
                maxLines = maxLines,
                imageHeader = imageHeader,
                onMediaClick = {
                    uriHandler.openUri(
                        DeeplinkRoute.Media.Image(it, previewUrl = null).toUri(),
                    )
                },
            )
        }
    ProvideTextStyle(value = textStyle) {
        CompositionLocalProvider(
            LocalLayoutDirection provides layoutDirection,
        ) {
            RichText(
                modifier = modifier,
                style = context.style,
            ) {
                RenderElement(context, element)
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RichTextScope.RenderElement(
    context: RenderContext,
    element: Element,
) {
    val name = element.tagName().lowercase()
    when (name) {
        "header" -> {
            // ignore
        }

        "code" -> {
            with(context.builder) {
                append(context.spacing.beforeInline())
                withFormat(RichTextString.Format.Code) {
                    append(element.text())
                }
            }
            context.spacing.inlineAppended()
        }

        "blockquote" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            BlockQuote {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "strong" -> {
            with(context.builder) {
                withFormat(RichTextString.Format.Bold) {
                    element.childNodes().forEach {
                        RenderNode(context, it)
                    }
                }
            }
        }

        "em" -> {
            with(context.builder) {
                withFormat(RichTextString.Format.Italic) {
                    element.childNodes().forEach {
                        RenderNode(context, it)
                    }
                }
            }
        }

        "body" -> {
            element.childNodes().forEach {
                RenderNode(context, it)
            }
        }

        "br" -> {
            context.builder.append("\n")
            context.spacing.lineBreak()
        }

        // Inline text cannot change size inside one rich string, so small text stays plain.
        "small" -> {
            element.childNodes().forEach {
                RenderNode(context, it)
            }
        }

        "del", "s" -> {
            with(context.builder) {
                withFormat(RichTextString.Format.Strikethrough) {
                    element.childNodes().forEach {
                        RenderNode(context, it)
                    }
                }
            }
        }

        "a" -> {
            val href = rssLinkDestination(element)
            if (href != null) {
                with(context.builder) {
                    withFormat(
                        RichTextString.Format.Link(destination = href),
                    ) {
                        element.childNodes().forEach {
                            RenderNode(context, it)
                        }
                    }
                }
            } else {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
            }
        }

        "u" -> {
            with(context.builder) {
                withFormat(RichTextString.Format.Underline) {
                    element.childNodes().forEach {
                        RenderNode(context, it)
                    }
                }
            }
        }

        "img" -> {
            val src = element.resolvedSrc()
            val alt = element.attribute("alt")?.value
            // A read-receipt beacon: never load it, and show nothing in its place.
            val beacon =
                !src.isNullOrEmpty() &&
                    org.crux.rss.TrackerPixels.isTracker(
                        src,
                        element.attribute("width")?.value,
                        element.attribute("height")?.value,
                    )
            if (beacon) {
                Unit
            } else if (!src.isNullOrEmpty()) {
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
                SubcomposeNetworkImage(
                    src,
                    contentDescription = alt,
                    modifier =
                        Modifier
                            .clickable {
                                context.onMediaClick(src)
                            }.fillMaxSize(),
                    customHeaders = context.imageHeader,
                )
            } else {
                if (!alt.isNullOrBlank()) {
                    context.builder.append(context.spacing.beforeInline() + alt)
                    context.spacing.inlineAppended()
                }
            }
        }

        "pre" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            CodeBlock(element.text())
        }

        "span" -> {
            element.childNodes().forEach {
                RenderNode(context, it)
            }
        }

        "ul", "ol" -> {
            // An item holding only a picture still counts.
            val items = element.children().filter { it.hasText() || it.select("img").isNotEmpty() }
            if (items.isNotEmpty()) {
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
                FormattedList(
                    if (name == "ol") ListType.Ordered else ListType.Unordered,
                    items = items,
                ) {
                    RenderNode(context, it)
                    with(context) {
                        RenderTextAndReset(
                            modifier =
                                Modifier
                                    .fillMaxWidth(),
                        )
                    }
                }
            }
        }

        "h1" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            Heading(1) {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "h2" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            Heading(2) {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "h3" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            Heading(3) {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "h4" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            Heading(4) {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "h5" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            Heading(5) {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "h6" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            Heading(6) {
                element.childNodes().forEach {
                    RenderNode(context, it)
                }
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "figcaption" -> {
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
            element.childNodes().forEach {
                RenderNode(context, it)
            }
            val base = LocalTextStyle.current
            val captionStyle =
                if (base.fontSize.isSpecified) base.copy(fontSize = base.fontSize * 0.85f) else base
            ProvideTextStyle(value = captionStyle) {
                with(context) {
                    RenderTextAndReset(
                        modifier =
                            Modifier
                                .fillMaxWidth(),
                    )
                }
            }
        }

        "p", "div" -> {
            element.childNodes().forEach {
                RenderNode(context, it)
            }
            with(context) {
                RenderTextAndReset(
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                )
            }
        }

        else -> {
            element.childNodes().forEach {
                RenderNode(context, it)
            }
        }
    }
}

@Composable
private fun RichTextScope.RenderNode(
    context: RenderContext,
    node: Node,
) {
    when (node) {
        is Element -> {
            RenderElement(context, node)
        }

        is TextNode -> {
            context.builder.append(context.spacing.text(node.text()))
        }

        else -> {}
    }
}

private class RenderContext(
    val style: RichTextStyle,
    val overflow: TextOverflow,
    val softWrap: Boolean,
    val maxLines: Int,
    val imageHeader: ImmutableMap<String, String>?,
    val onMediaClick: (String) -> Unit,
) {
    var builder = RichTextString.Builder()
        private set
    val spacing = BlockTextSpacing()

    fun getTextAndReset(): RichTextString? {
        val result = builder.toRichTextString()
        builder = RichTextString.Builder()
        spacing.reset()
        return result.takeIf { it.text.isNotEmpty() && it.text.isNotBlank() }
    }

    @Composable
    fun RichTextScope.RenderTextAndReset(modifier: Modifier = Modifier) {
        getTextAndReset()?.let {
            Text(
                text = it,
                modifier = modifier,
                overflow = overflow,
                softWrap = softWrap,
                maxLines = maxLines,
            )
        }
    }
}
