package org.crux.ui.screen.status.action

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.crux.data.ai.scribe.PostSource
import org.crux.data.repository.DebugRepository
import java.io.File
import java.io.IOException

private const val FILE_NAME = "post_draft.json"

/**
 * Keeps the last post somebody changed, in one file only Crux can read. Android may close Crux while they
 * look something up elsewhere; the next time the same article's post sheet opens, their work is in it.
 *
 * Closing the sheet on purpose removes the file.
 */
internal class PostDraftStore(
    file: File,
) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, FILE_NAME))

    private val file = AtomicFile(file)

    fun keep(
        source: PostSource,
        draft: PostDraft,
    ): Job = inOrder { write(KeptDraft(source.address, draft.toSavedText())) }

    /** Leaves the work on any other article alone. */
    fun forget(source: PostSource): Job = inOrder { if (read()?.address == source.address) file.delete() }

    suspend fun find(source: PostSource): PostDraft? =
        withContext(oneAtATime) { read()?.takeIf { it.address == source.address }?.let { postDraftFrom(it.draft) } }

    private fun read(): KeptDraft? =
        try {
            if (file.baseFile.exists()) Json.decodeFromString<KeptDraft>(file.readFully().decodeToString()) else null
        } catch (e: IOException) {
            DebugRepository.error(e)
            null
        } catch (e: SerializationException) {
            // Written by another version of Crux.
            DebugRepository.error(e)
            null
        }

    private fun write(kept: KeptDraft) {
        try {
            val out = file.startWrite()
            try {
                out.write(Json.encodeToString(kept).encodeToByteArray())
                file.finishWrite(out)
            } catch (e: IOException) {
                file.failWrite(out)
                throw e
            }
        } catch (e: IOException) {
            // The work is still on the screen; only the copy for a closed app is missing.
            DebugRepository.error(e)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private companion object {
        /** Shared by every sheet: what one writes last must not be overtaken by an older write. */
        val oneAtATime = Dispatchers.IO.limitedParallelism(1)

        /** Outlives the sheet, which is gone while its file is still being removed. */
        val scope = CoroutineScope(SupervisorJob() + oneAtATime)

        fun inOrder(work: () -> Unit): Job = scope.launch { work() }
    }
}

private val PostSource.address: String get() = url.ifBlank { title }

@Serializable
private data class KeptDraft(
    val address: String,
    val draft: String,
)
