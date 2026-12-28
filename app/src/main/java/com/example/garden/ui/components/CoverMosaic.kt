package com.example.garden.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.garden.database.entities.ImageData
import com.example.garden.ui.utils.isNull

/** Своя обложка, а если её нет, мозаика 2×2 из обложек того, что внутри. */
@Composable
fun CoverMosaic(
    image: ImageData,
    images: List<ImageData>,
    modifier: Modifier = Modifier
) {
    val covers = images.filter { !it.isNull() }.distinct()

    when {
        !image.isNull() -> AppAsyncImage(imageData = image, modifier = modifier)
        covers.size < 4 -> AppAsyncImage(imageData = covers.firstOrNull(), modifier = modifier)
        else -> Column(modifier = modifier) {
            covers.take(4).chunked(2).forEach { row ->
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    row.forEach { cover ->
                        AppAsyncImage(
                            imageData = cover,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}
