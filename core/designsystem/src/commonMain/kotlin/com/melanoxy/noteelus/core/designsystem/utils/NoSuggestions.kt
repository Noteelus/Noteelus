package com.melanoxy.noteelus.core.designsystem.utils

import androidx.compose.runtime.Composable

// The fields inside ask their keyboard for no suggestions and no autocorrect: the raw editor holds
// markup, which a keyboard "corrects" into words (Visite became Visited). Only a phone has such a
// keyboard to ask; Compose's autoCorrectEnabled = false does not reach Gboard alone
@Composable
expect fun NoSuggestions(content: @Composable () -> Unit)
