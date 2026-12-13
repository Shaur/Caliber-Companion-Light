package org.home.ccl.core

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

data class UiText(
    @param:StringRes val stringRes: Int,
    val args: List<Any> = emptyList(),
)

@Composable
fun UiText.asString(): String = stringResource(stringRes, *args.toTypedArray())
