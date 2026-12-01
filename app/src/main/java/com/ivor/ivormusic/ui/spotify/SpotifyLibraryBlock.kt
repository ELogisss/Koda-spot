package com.ivor.ivormusic.ui.spotify

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.spotify.SpotifyApiException
import com.ivor.ivormusic.data.spotify.SpotifyApiFailure
import com.ivor.ivormusic.data.spotify.SpotifyAuth
import com.ivor.ivormusic.data.spotify.SpotifyLibraryState
import com.ivor.ivormusic.data.spotify.SpotifyPlaybackMode
import com.ivor.ivormusic.data.spotify.SpotifyPlaybackModeStore
import com.ivor.ivormusic.data.spotify.SpotifyPlaylistItem
import com.ivor.ivormusic.data.spotify.SpotifyWebApi

@Composable
fun SpotifyLibraryBlock(
    slot: SpotifyBlockSlot,
    onRetry: () -> Unit = {},
    onOpenPlaylist: (SpotifyPlaylistItem) -> Unit = {},
    onOpen: (String) -> Unit = {},
    onPlay: (String) -> Unit = {},
) {
    val context: Context = LocalContext.current
    val playbackModeStore = SpotifyPlaybackModeStore(context)
    val playbackMode = playbackModeStore.mode.collectAsState().value

    val shouldDraw = when {
        slot == SpotifyBlockSlot.TOP && playbackMode == SpotifyPlaybackMode.SPOTIFY_PREFERRED -> true
        slot == SpotifyBlockSlot.BOTTOM && playbackMode == SpotifyPlaybackMode.YOUTUBE_MUSIC -> true
        else -> false
    }
    if (!shouldDraw) return

    val spotifyAuth = remember { SpotifyAuth.get(context) }
    val spotifyState = spotifyAuth.state.collectAsState().value
    val spotifyApi = remember { SpotifyWebApi.get(context) }
    var spotifyLibraryState by remember { mutableStateOf(SpotifyLibraryState()) }
    var spotifyLibraryLoaded by remember { mutableStateOf(false) }
    var spotifyLibraryRetry by mutableIntStateOf(0)
    var showLikedSongs by remember { mutableStateOf(false) }

    LaunchedEffect(spotifyState.connected, spotifyLibraryRetry) {
        if (!spotifyState.connected) {
            spotifyLibraryState = SpotifyLibraryState()
            spotifyLibraryLoaded = false
            return@LaunchedEffect
        }
        if (spotifyLibraryLoaded) return@LaunchedEffect
        spotifyLibraryState = spotifyLibraryState.copy(loading = true, failure = null)
        try {
            val tracks = spotifyApi.savedTracks().distinctBy { it.id }
            val playlists = spotifyApi.playlists().distinctBy { it.uri }
            spotifyLibraryState = SpotifyLibraryState(tracks = tracks, playlists = playlists)
            spotifyLibraryLoaded = true
            Log.d(
                "SpotifyLibraryBlock",
                "loaded tracks=${tracks.size} uniqueTrackIds=${tracks.map { it.id }.toSet().size} " +
                        "playlists=${playlists.size} uniqueUris=${playlists.map { it.uri }.toSet().size}"
            )
        } catch (e: SpotifyApiException) {
            spotifyLibraryState = spotifyLibraryState.copy(loading = false, failure = e.failure)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            spotifyLibraryState = spotifyLibraryState.copy(
                loading = false,
                failure = SpotifyApiFailure.NETWORK,
            )
        }
    }

    if (showLikedSongs) {
        SpotifyLikedSongsScreen(
            slot = slot,
            onClose = { showLikedSongs = false },
        )
        return
    }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SpotifyMark(Modifier.size(16.dp))
        Text(
            text = stringResource(R.string.spotify_library_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }

    when {
        spotifyLibraryState.loading && spotifyLibraryState.tracks.isEmpty() && spotifyLibraryState.playlists.isEmpty() ->
            SpotifyLoadingRow()

        spotifyLibraryState.failure != null && spotifyLibraryState.tracks.isEmpty() && spotifyLibraryState.playlists.isEmpty() ->
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                SpotifyFailureRow(spotifyLibraryState.failure)
                OutlinedButton(onClick = onRetry) {
                    Text(stringResource(R.string.spotify_retry))
                }
            }

        spotifyLibraryState.tracks.isEmpty() && spotifyLibraryState.playlists.isEmpty() ->
            Text(
                stringResource(R.string.spotify_library_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
    }

    if (spotifyLibraryState.tracks.isNotEmpty()) {
        SpotifyLikedSongsCard(
            trackCount = spotifyLibraryState.tracks.size,
            onClick = { showLikedSongs = true },
        )
    }

    if (spotifyLibraryState.playlists.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SpotifyMark(Modifier.size(16.dp))
            Text(
                stringResource(R.string.spotify_playlists),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            stringResource(R.string.spotify_playlists_followed_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )
        Column {
            spotifyLibraryState.playlists.forEach { playlist ->
                SpotifyPlaylistRow(
                    playlist = playlist,
                    onPlay = {
                        if (playlist.owned) onOpenPlaylist(playlist) else onPlay(playlist.uri)
                    },
                    onOpen = { onOpen(playlist.webUrl) },
                )
            }
        }
    }
}