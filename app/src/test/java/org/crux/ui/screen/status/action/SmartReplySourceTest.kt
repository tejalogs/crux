package org.crux.ui.screen.status.action

import org.crux.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartReplySourceTest {
    @Test
    fun sourceAfterAnAttempt() {
        assertEquals(SmartReplySource.OnDeviceModel, smartReplySourceAfterAttempt(modelAnswered = true, hasDownloadedModel = true))
        assertEquals(SmartReplySource.ModelFailed, smartReplySourceAfterAttempt(modelAnswered = false, hasDownloadedModel = true))
        assertEquals(SmartReplySource.ModelMissing, smartReplySourceAfterAttempt(modelAnswered = false, hasDownloadedModel = false))
    }

    @Test
    fun badgeSaysWhatIsHappening() {
        assertEquals(R.string.smart_reply_badge_loading_model, smartReplyBadgeRes(true, true, SmartReplySource.Waiting))
        assertEquals(R.string.smart_reply_neural_synthesis, smartReplyBadgeRes(true, false, SmartReplySource.Waiting))
        assertEquals(R.string.smart_reply_model_on_device_ai, smartReplyBadgeRes(false, false, SmartReplySource.OnDeviceModel))
        assertEquals(R.string.smart_reply_badge_no_model, smartReplyBadgeRes(false, false, SmartReplySource.ModelMissing))
        assertEquals(R.string.smart_reply_badge_no_answer, smartReplyBadgeRes(false, false, SmartReplySource.ModelFailed))
    }

    @Test
    fun aNoteExplainsMissingRepliesOnly() {
        assertEquals(R.string.smart_reply_note_no_model, smartReplyFallbackNoteRes(SmartReplySource.ModelMissing))
        assertEquals(R.string.smart_reply_note_model_failed, smartReplyFallbackNoteRes(SmartReplySource.ModelFailed))
        assertNull(smartReplyFallbackNoteRes(SmartReplySource.OnDeviceModel))
        assertNull(smartReplyFallbackNoteRes(SmartReplySource.Waiting))
        assertEquals(
            R.string.smart_reply_note_model_failed_kept,
            smartReplyFallbackNoteRes(SmartReplySource.ModelFailed, hasKeptReply = true),
        )
    }
}
