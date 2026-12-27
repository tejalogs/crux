package org.crux.ui.screen.status.action

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.crux.data.ai.scribe.PostKind
import org.crux.data.ai.scribe.PostLength
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideLayout
import org.crux.data.ai.scribe.SlideTemplate
import org.crux.data.repository.DebugRepository
import org.crux.ui.screen.home.LiveWebSite

/** Keeps a draft while another screen covers the sheet. Only what was chosen and typed: the article is not in it. */
internal val PostDraftSaver: Saver<PostDraft, String> = Saver(save = { it.toSavedText() }, restore = ::postDraftFrom)

internal fun PostDraft.toSavedText(): String = Json.encodeToString(SavedDraft.of(this))

/** Null when [saved] comes from another version of Crux. The sheet then starts afresh. */
internal fun postDraftFrom(saved: String): PostDraft? =
    try {
        Json.decodeFromString<SavedDraft>(saved).draft()
    } catch (e: SerializationException) {
        DebugRepository.error(e)
        null
    }

@Serializable
private data class SavedDraft(
    val chosenKind: PostKind?,
    val length: PostLength,
    val ownView: String,
    val texts: List<SavedText>,
    val slides: Map<PostKind, List<SavedSlide>>,
    val template: SlideTemplate,
    val shorterLines: Map<String, String>,
    val withPictures: Boolean,
    val sites: List<LiveWebSite>,
) {
    fun draft(): PostDraft =
        PostDraft(
            chosenKind = chosenKind,
            length = length,
            ownView = ownView,
            editedTexts = texts.associate { PostForm(it.kind, it.length) to it.text },
            editedSlides = slides.mapValues { (_, saved) -> saved.map { Slide(it.layout, it.text, it.detail, it.figure) } },
            template = template,
            shorterLines = shorterLines,
            withPictures = withPictures,
            sites = sites.toSet(),
        )

    companion object {
        fun of(draft: PostDraft): SavedDraft =
            SavedDraft(
                chosenKind = draft.chosenKind,
                length = draft.length,
                ownView = draft.ownView,
                texts = draft.editedTexts.map { (form, text) -> SavedText(form.kind, form.length, text) },
                slides = draft.editedSlides.mapValues { (_, all) -> all.map { SavedSlide(it.layout, it.text, it.detail, it.figure) } },
                template = draft.template,
                shorterLines = draft.shorterLines,
                withPictures = draft.withPictures,
                sites = draft.sites.toList(),
            )
    }
}

@Serializable
private data class SavedText(
    val kind: PostKind,
    val length: PostLength,
    val text: String,
)

@Serializable
private data class SavedSlide(
    val layout: SlideLayout,
    val text: String,
    val detail: String,
    val figure: String,
)
