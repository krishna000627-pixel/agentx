package dev.agentx.domain.chat

import dev.agentx.data.files.AttachedFiles
import dev.agentx.data.files.FileKinds
import dev.agentx.data.media.InlineMediaStore
import dev.agentx.data.remote.services.AgyModelService
import dev.agentx.domain.model.ChatAttachment

/** Bind trajectory processing to the current bridge and the app's live model registry. */
class TrajectoryEngine(toolPreviews: Boolean = false) : TrajectoryProcessor(toolPreviews, InlineMediaStore) {
    override fun resolveCloudModel(name: String) = AgyModelService.modelEnumForCloudName(name)
    override fun formatSize(bytes: Long) = FileKinds.formatSize(bytes)
    override fun attachedFiles(text: String, idPrefix: String) = extractAttachedFiles(text, idPrefix)
    override fun visiblePrompt(text: String) = dev.agentx.data.agent.PromptText.cleanTitle(text).trim()
}

internal fun extractAttachedFiles(text: String, idPrefix: String): List<ChatAttachment> =
    AttachedFiles.extract(text, idPrefix).second
