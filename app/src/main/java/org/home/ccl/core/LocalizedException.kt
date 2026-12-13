package org.home.ccl.core

import androidx.annotation.StringRes
import java.io.IOException

open class LocalizedException(
    @StringRes val messageRes: Int,
    val args: List<Any> = emptyList(),
) : IOException()

class LocalizedInputException(
    @StringRes val messageRes: Int,
) : IllegalArgumentException()
