package org.crux.ui.screen.status.action

import androidx.annotation.StringRes
import org.crux.R

/** Where Smart Reply stands with the on-device model, the only source of replies. */
internal enum class SmartReplySource {
    /** The model has not answered yet on this angle; an earlier reply may still be shown. */
    Waiting,

    /** The on-device model wrote the replies. */
    OnDeviceModel,

    /** No model is downloaded, so the latest attempt wrote nothing; an earlier reply may still be shown. */
    ModelMissing,

    /** A model is downloaded but the latest attempt failed or answered with nothing; an earlier reply may still be shown. */
    ModelFailed,
}

/** The header badge: what is happening now, or what wrote the replies. */
@StringRes
internal fun smartReplyBadgeRes(
    isRefining: Boolean,
    isLoadingModel: Boolean,
    source: SmartReplySource,
): Int =
    when {
        isRefining && isLoadingModel -> R.string.smart_reply_badge_loading_model
        isRefining -> R.string.smart_reply_neural_synthesis
        source == SmartReplySource.ModelMissing -> R.string.smart_reply_badge_no_model
        source == SmartReplySource.ModelFailed -> R.string.smart_reply_badge_no_answer
        else -> R.string.smart_reply_model_on_device_ai
    }

/**
 * A line under the draft explaining why the latest attempt wrote nothing, or null when nothing
 * needs saying. When [hasKeptReply] an earlier reply is still shown, and a failed attempt says so.
 */
@StringRes
internal fun smartReplyFallbackNoteRes(
    source: SmartReplySource,
    hasKeptReply: Boolean = false,
): Int? =
    when (source) {
        SmartReplySource.ModelMissing -> R.string.smart_reply_note_no_model
        SmartReplySource.ModelFailed ->
            if (hasKeptReply) R.string.smart_reply_note_model_failed_kept else R.string.smart_reply_note_model_failed
        SmartReplySource.Waiting, SmartReplySource.OnDeviceModel -> null
    }

/** Where the replies came from after one generation attempt. */
internal fun smartReplySourceAfterAttempt(
    modelAnswered: Boolean,
    hasDownloadedModel: Boolean,
): SmartReplySource =
    when {
        modelAnswered -> SmartReplySource.OnDeviceModel
        hasDownloadedModel -> SmartReplySource.ModelFailed
        else -> SmartReplySource.ModelMissing
    }
