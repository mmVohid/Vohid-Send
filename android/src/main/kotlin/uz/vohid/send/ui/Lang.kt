package uz.vohid.send.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ilova tili: o'zbekcha (standart) yoki inglizcha. O'zgarsa ekranlar qayta chiziladi. */
var english by mutableStateOf(false)

fun tr(uz: String, en: String) = if (english) en else uz
