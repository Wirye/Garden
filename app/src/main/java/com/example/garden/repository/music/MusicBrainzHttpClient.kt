package com.example.garden.repository.music

import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.encodedPath

/**
 * Клип в MusicBrainz это отдельная запись, связанная с треком. В musicBrainz-kt попросить такие связи
 * вместе с альбомом нельзя (в ReleaseInclude нет recording-rels), поэтому они дописываются в готовый запрос.
 * Лишних запросов это не добавляет.
 */
private val AlbumClips = createClientPlugin("AlbumClips") {
    onRequest { request, _ ->
        val include = request.url.parameters["inc"].orEmpty()
        if ("/ws/2/release/" in request.url.encodedPath && "recording-level-rels" in include) {
            request.url.parameters["inc"] = "$include recording-rels"
        }
    }
}

fun createMusicBrainzHttpClient(): HttpClient =
    (createLoggingHttpClient("MusicBrainz") ?: HttpClient()).config { install(AlbumClips) }
