package com.example.garden.ui.components

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector

/** Дополнительный пункт в меню карточки, кроме «Редактировать» и «Удалить» */
data class CardExtraAction(
    @StringRes val titleId: Int,
    val icon: ImageVector,
    val onClick: () -> Unit
)
