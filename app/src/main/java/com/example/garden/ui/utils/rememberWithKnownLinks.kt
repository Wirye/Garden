package com.example.garden.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.garden.database.entities.ObjectData
import com.example.garden.utils.withKnownLink
import com.example.garden.viewmodel.MusicPagesViewModel

/** Те же треки со ссылками, которые нашлись или которые указал пользователь уже после загрузки страницы. */
@Composable
fun MusicPagesViewModel.rememberWithKnownLinks(tracks: List<ObjectData.Card.Music>): List<ObjectData.Card.Music> {
    val links by this.links.collectAsStateWithLifecycle()
    return remember(tracks, links) { tracks.map { it.withKnownLink(links) } }
}
