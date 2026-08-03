package com.autosphere.app.domain.usecase

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.flatMap
import com.autosphere.app.data.importer.PromptQueueParser
import com.autosphere.app.domain.repository.PromptRepository
import javax.inject.Inject

/** Report shown to the user after an import. */
data class ImportSummary(
    val queueName: String?,
    val imported: Int,
    val skipped: List<String>,
)

/**
 * Parses a prompt-queue file and persists the valid items.
 *
 * Import is additive — it never clears the existing queue. Wiping thousands of
 * scheduled prompts because someone tapped "Import" a second time would be an
 * unforgivable surprise; items with matching ids are updated in place instead.
 */
class ImportPromptQueueUseCase @Inject constructor(
    private val parser: PromptQueueParser,
    private val prompts: PromptRepository,
) {

    /**
     * @param accountId tags every imported item with an owning account. Null
     *   imports into the global pool, which is what the "Global / Default"
     *   context does.
     */
    suspend operator fun invoke(
        content: String,
        accountId: String? = null,
    ): AppResult<ImportSummary> =
        parser.parse(content).flatMap { parsed ->
            val scoped = parsed.prompts.map { it.copy(accountId = accountId) }
            prompts.upsertAll(scoped).flatMap { count ->
                AppResult.Success(
                    ImportSummary(
                        queueName = parsed.queueName,
                        imported = count,
                        skipped = parsed.skipped,
                    ),
                )
            }
        }
}
