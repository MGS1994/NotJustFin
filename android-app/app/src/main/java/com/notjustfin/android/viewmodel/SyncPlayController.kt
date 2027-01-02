package com.notjustfin.android.viewmodel

import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SyncPlayManager
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.data.UnifiedMediaMapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Coordinates Jellyfin SyncPlay (Watch Together) actions on behalf of [NotJustFinViewModel].
 */
internal class SyncPlayController(
    private val scope: CoroutineScope,
    private val getUiState: () -> NotJustFinUiState,
    private val lookupItemById: (String) -> UnifiedMediaItem?,
    private val onStartPlayback: (UnifiedMediaItem, startFromBeginning: Boolean, startPositionMsOverride: Long?) -> Unit
) {
    fun refreshGroups() {
        val sess = getUiState().session ?: return
        scope.launch {
            SyncPlayManager.refreshGroups(sess)
        }
    }

    fun createRoom(groupName: String) {
        val sess = getUiState().session ?: return
        scope.launch {
            SyncPlayManager.createRoom(sess, groupName)
        }
    }

    fun joinRoom(groupId: String) {
        val sess = getUiState().session ?: return
        scope.launch {
            SyncPlayManager.joinRoom(sess, groupId)
        }
    }

    fun leaveRoom() {
        val sess = getUiState().session
        scope.launch {
            SyncPlayManager.leaveRoom(sess)
        }
    }

    fun startOnItem(item: UnifiedMediaItem, startPositionMs: Long = 0L) {
        val sess = getUiState().session ?: return
        val jfId = item.jellyfinItem?.id ?: item.id.removePrefix("jf:")
        scope.launch {
            if (SyncPlayManager.state.value.activeGroup == null) {
                SyncPlayManager.createRoom(sess, "${sess.username}'s Watch Party")
            }
            SyncPlayManager.startItemInRoom(sess, jfId, startPositionMs)
            onStartPlayback(item, false, startPositionMs)
        }
    }

    suspend fun handleQueueItem(itemId: String, startPositionMs: Long) {
        val state = getUiState()
        val sess = state.session ?: return
        val currentPlayingJfId = state.activePlayback?.item?.jellyfinItem?.id
            ?: state.activePlayback?.item?.id?.removePrefix("jf:")
        if (currentPlayingJfId == itemId) return

        val resolved = lookupItemById("jf:$itemId") ?: runCatching {
            val service = JellyfinClient.createService(sess.serverUrl)
            val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
            val detail = service.getItemDetail(auth, sess.userId, itemId)
            UnifiedMediaMapper.fromJellyfin(sess, detail)
        }.getOrNull() ?: return

        onStartPlayback(resolved, startPositionMs < 2000L, startPositionMs)
    }
}
