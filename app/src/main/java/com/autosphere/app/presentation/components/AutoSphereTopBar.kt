package com.autosphere.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autosphere.app.R
import com.autosphere.app.domain.model.SocialAccount

/**
 * The app-wide top bar.
 *
 * Its title *is* the account switcher. That is deliberate: the active account
 * changes what every tab below shows, so it has to be the most prominent piece
 * of state on screen — a small chip tucked into the actions row would let
 * someone edit the wrong account's settings without noticing.
 *
 * @param accounts active accounts only; paused ones are not selectable.
 * @param activeAccount null renders the "Global / Default" context.
 * @param onAddAccount launches the Meta OAuth flow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoSphereTopBar(
    accounts: List<SocialAccount>,
    activeAccount: SocialAccount?,
    onSelectAccount: (String?) -> Unit,
    onAddAccount: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLanguagePicker: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    TopAppBar(
        modifier = modifier,
        title = {
            TextButton(onClick = { expanded = true }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccountAvatar(account = activeAccount)

                    Column(modifier = Modifier.widthIn(max = 200.dp)) {
                        Text(
                            text = activeAccount?.displayHandle
                                ?: stringResource(R.string.account_context_global),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = activeAccount?.platform?.displayName
                                ?: stringResource(R.string.account_context_all_accounts),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }

                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = stringResource(R.string.account_switcher_open),
                    )
                }
            }

            AccountDropdown(
                expanded = expanded,
                accounts = accounts,
                activeAccountId = activeAccount?.id,
                onDismiss = { expanded = false },
                onSelect = {
                    expanded = false
                    onSelectAccount(it)
                },
                onAddAccount = {
                    expanded = false
                    onAddAccount()
                },
            )
        },
        actions = {
            if (onOpenLanguagePicker != null) {
                IconButton(onClick = onOpenLanguagePicker) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = stringResource(R.string.settings_language),
                    )
                }
            }
        },
    )
}

@Composable
private fun AccountDropdown(
    expanded: Boolean,
    accounts: List<SocialAccount>,
    activeAccountId: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
    onAddAccount: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        // Global always first and always present, so there is a way back to
        // "see everything" even with zero accounts connected.
        DropdownMenuItem(
            text = { Text(stringResource(R.string.account_context_global)) },
            onClick = { onSelect(null) },
            leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null) },
            trailingIcon = {
                if (activeAccountId == null) {
                    Icon(Icons.Filled.Check, contentDescription = null)
                }
            },
        )

        if (accounts.isNotEmpty()) {
            HorizontalDivider()
        }

        accounts.forEach { account ->
            DropdownMenuItem(
                text = {
                    Column {
                        Text(account.displayHandle)
                        Text(
                            account.platform.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onClick = { onSelect(account.id) },
                leadingIcon = { AccountAvatar(account = account) },
                trailingIcon = {
                    if (activeAccountId == account.id) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                    }
                },
            )
        }

        HorizontalDivider()

        DropdownMenuItem(
            text = { Text(stringResource(R.string.account_add)) },
            onClick = onAddAccount,
            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
        )
    }
}

/**
 * Avatar, falling back to a globe for the global context, a missing image, *or*
 * a load failure — Meta's CDN avatar URLs expire, and the bare `AsyncImage` this
 * replaced left a blank hole in the switcher when one did.
 */
@Composable
private fun AccountAvatar(account: SocialAccount?) {
    AvatarImage(
        url = account?.avatarUrl,
        size = AVATAR_SIZE,
        fallback = {
            Icon(
                imageVector = Icons.Filled.Public,
                contentDescription = null,
                modifier = Modifier.size(AVATAR_SIZE),
                tint = MaterialTheme.colorScheme.primary,
            )
        },
    )
}

private val AVATAR_SIZE = 28.dp
