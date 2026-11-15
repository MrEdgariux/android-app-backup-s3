package lt.mredgariux.mediatos3.gallery

import android.app.RecoverableSecurityException
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.content.ContentResolver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lt.mredgariux.mediatos3.data.db.BackupItemEntity
import lt.mredgariux.mediatos3.domain.model.MediaType
import lt.mredgariux.mediatos3.domain.model.StorageException

internal data class GalleryViewer(
    val item: BackupItemEntity,
    val source: GallerySource? = null,
    val photo: Bitmap? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val systemDelete: IntentSender? = null
)

@HiltViewModel
internal class GalleryViewModel @Inject constructor(
    private val gallery: BackupGallery,
    private val resolver: ContentResolver
) : ViewModel() {
    val items = gallery.items
    private val mutableViewer = MutableStateFlow<GalleryViewer?>(null)
    val viewer = mutableViewer.asStateFlow()
    private val mutableNotice = MutableStateFlow<String?>(null)
    val notice = mutableNotice.asStateFlow()
    private var load: Job? = null
    private var deletion: DeletionTarget? = null

    suspend fun thumbnail(item: BackupItemEntity): Bitmap? = try {
        gallery.thumbnail(item)
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        null
    }

    fun open(item: BackupItemEntity) {
        close()
        mutableViewer.value = GalleryViewer(item)
        load = viewModelScope.launch {
            var source: GallerySource? = null
            try {
                source = gallery.open(item)
                val photo = if (item.mediaType == MediaType.PHOTO) {
                    checkNotNull(gallery.photo(source)) { "This image could not be decoded" }
                } else null
                mutableViewer.value = GalleryViewer(item, source, photo)
                source = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mutableViewer.value = GalleryViewer(item, message = errorText(failure, "Could not open this backup"))
            } finally {
                source?.close()
            }
        }
    }

    fun close() {
        if (mutableViewer.value?.busy == true) return
        load?.cancel()
        mutableViewer.value?.source?.close()
        mutableViewer.value = null
        deletion = null
    }

    fun restore(destination: Uri? = null) = act("Could not restore this item") { current ->
        val restored = gallery.restore(current.item, destination, current.source)
        updateMessage(if (restored) "Saved to your phone" else "This item is already on your phone")
    }

    fun delete() = act("Could not delete this item") { current ->
        val target = gallery.prepareDeletion(current.item)
        deletion = target
        val uri = target.localUri
        when {
            uri == null -> finishDeletion(target)
            Build.VERSION.SDK_INT >= 30 -> requestSystemDelete(MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender)
            else -> deleteLocalAndRemote(target)
        }
    }

    private suspend fun deleteLocalAndRemote(target: DeletionTarget) {
        try {
            gallery.deleteLocal(target)
        } catch (failure: SecurityException) {
            if (Build.VERSION.SDK_INT == 29 && failure is RecoverableSecurityException) {
                requestSystemDelete(failure.userAction.actionIntent.intentSender)
                return
            }
            throw failure
        }
        finishDeletion(target)
    }

    fun systemDeleteLaunched() {
        mutableViewer.value = mutableViewer.value?.copy(systemDelete = null)
    }

    fun deletePermissionDenied() {
        updateMessage("Android did not grant permission to delete the phone copy.")
    }

    private fun requestSystemDelete(sender: IntentSender) {
        mutableViewer.value = mutableViewer.value?.copy(systemDelete = sender)
    }

    fun systemDeleteResult(approved: Boolean) {
        val target = deletion ?: return
        if (!approved) {
            deletion = null
            mutableViewer.value = mutableViewer.value?.copy(busy = false, message = "Deletion canceled", systemDelete = null)
            return
        }
        act("The phone copy may have been removed. Could not complete bucket deletion.", resume = true) {
            if (Build.VERSION.SDK_INT == 29) {
                gallery.deleteLocal(target)
            }
            finishDeletion(target)
        }
    }

    private suspend fun finishDeletion(target: DeletionTarget) {
        val published = gallery.deleteRemote(target)
        mutableViewer.value?.source?.close()
        mutableViewer.value = null
        deletion = null
        mutableNotice.value = if (published) "Deleted from your phone and bucket"
        else "Copies deleted. The recovery index could not be updated."
    }

    private fun act(fallback: String, resume: Boolean = false, block: suspend (GalleryViewer) -> Unit) {
        val current = mutableViewer.value ?: return
        if (current.busy && !resume) return
        load?.cancel()
        mutableViewer.value = current.copy(busy = true, message = null)
        viewModelScope.launch {
            try {
                block(current)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val localDeletionStarted = deletion?.localUri != null
                deletion = null
                val message = errorText(failure, fallback)
                updateMessage(if (localDeletionStarted) "$message The phone copy may already have been removed." else message)
            } finally {
                if (deletion == null) mutableViewer.value = mutableViewer.value?.copy(busy = false)
            }
        }
    }

    private fun updateMessage(message: String) {
        mutableViewer.value = mutableViewer.value?.copy(message = message)
    }

    private fun errorText(failure: Exception, fallback: String): String = when (failure) {
        is StorageException -> failure.message ?: fallback
        is IllegalStateException -> failure.message ?: fallback
        is SecurityException -> "$fallback Check media permissions."
        else -> fallback
    }

    override fun onCleared() {
        mutableViewer.value?.source?.close()
    }
}
