package com.autosphere.app.data.mapper

import com.autosphere.app.data.local.entity.AccountConfigEntity
import com.autosphere.app.data.local.entity.AccountEntity
import com.autosphere.app.data.local.entity.GlobalConfigEntity
import com.autosphere.app.domain.model.AiProviderType
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.PostingWindow
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.model.SocialPlatform
import java.time.Instant

/**
 * Account and configuration mapping.
 *
 * Both config tables map onto the *same* [AutomationConfig] domain model. That
 * is what makes "global vs. per-account override" a substitution rather than a
 * merge: the resolver picks one row or the other and hands back an identical
 * type, so no downstream code branches on where the values came from.
 */

// ---- Account ---------------------------------------------------------------

fun AccountEntity.toDomain(): SocialAccount = SocialAccount(
    id = id,
    platform = SocialPlatform.fromName(platformName),
    profileName = profileName,
    avatarUrl = avatarUrl,
    oauthTokenKey = oauthTokenKey,
    usesCustomConfig = usesCustomConfig,
    remoteUserId = remoteUserId,
    pageId = pageId,
    tokenExpiresAt = tokenExpiresAt?.let(Instant::ofEpochMilli),
    isActive = isActive,
    createdAt = Instant.ofEpochMilli(createdAt),
)

fun SocialAccount.toEntity(): AccountEntity = AccountEntity(
    id = id,
    platformName = platform.name,
    profileName = profileName,
    avatarUrl = avatarUrl,
    oauthTokenKey = oauthTokenKey,
    usesCustomConfig = usesCustomConfig,
    remoteUserId = remoteUserId,
    pageId = pageId,
    tokenExpiresAt = tokenExpiresAt?.toEpochMilli(),
    isActive = isActive,
    createdAt = createdAt.toEpochMilli(),
)

// ---- Per-account config ----------------------------------------------------

fun AccountConfigEntity.toDomain(): AutomationConfig = AutomationConfig(
    provider = AiProviderType.fromName(aiProviderName),
    apiKeyAlias = apiKeyAlias,
    customBaseUrl = customBaseUrl,
    textModel = textModel,
    imageModel = imageModel,
    generationTimeMinutes = generationTimeMinutes,
    postingWindow = PostingWindow(postingWindowStartMinutes, postingWindowEndMinutes),
    autoPostEnabled = autoPostEnabled,
    customThemeTag = customThemeTag,
    checkIntervalMinutes = checkIntervalMinutes,
    dailyPostLimit = dailyPostLimit,
)

fun AutomationConfig.toAccountEntity(accountId: String): AccountConfigEntity =
    AccountConfigEntity(
        accountId = accountId,
        aiProviderName = provider.name,
        apiKeyAlias = apiKeyAlias,
        customBaseUrl = customBaseUrl,
        textModel = textModel,
        imageModel = imageModel,
        generationTimeMinutes = generationTimeMinutes,
        postingWindowStartMinutes = postingWindow.startMinutes,
        postingWindowEndMinutes = postingWindow.endMinutes,
        autoPostEnabled = autoPostEnabled,
        customThemeTag = customThemeTag,
        checkIntervalMinutes = checkIntervalMinutes,
        dailyPostLimit = dailyPostLimit,
    )

// ---- Global config ---------------------------------------------------------

fun GlobalConfigEntity.toDomain(): AutomationConfig = AutomationConfig(
    provider = AiProviderType.fromName(defaultAiProviderName),
    apiKeyAlias = defaultApiKeyAlias,
    customBaseUrl = defaultCustomBaseUrl,
    textModel = defaultTextModel,
    imageModel = defaultImageModel,
    generationTimeMinutes = defaultGenerationTimeMinutes,
    postingWindow = PostingWindow(
        defaultPostingWindowStartMinutes,
        defaultPostingWindowEndMinutes,
    ),
    autoPostEnabled = defaultAutoPostEnabled,
    customThemeTag = defaultThemeTag,
    checkIntervalMinutes = defaultCheckIntervalMinutes,
    dailyPostLimit = defaultDailyPostLimit,
)

fun AutomationConfig.toGlobalEntity(): GlobalConfigEntity = GlobalConfigEntity(
    id = GlobalConfigEntity.SINGLETON_ID,
    defaultAiProviderName = provider.name,
    defaultApiKeyAlias = apiKeyAlias,
    defaultCustomBaseUrl = customBaseUrl,
    defaultTextModel = textModel,
    defaultImageModel = imageModel,
    defaultGenerationTimeMinutes = generationTimeMinutes,
    defaultPostingWindowStartMinutes = postingWindow.startMinutes,
    defaultPostingWindowEndMinutes = postingWindow.endMinutes,
    defaultAutoPostEnabled = autoPostEnabled,
    defaultThemeTag = customThemeTag,
    defaultCheckIntervalMinutes = checkIntervalMinutes,
    defaultDailyPostLimit = dailyPostLimit,
)
