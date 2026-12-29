package io.github.rajeshsub.tessera.feature.vault.backup

import android.content.ContentResolver
import android.net.Uri
import java.io.FileNotFoundException
import java.io.OutputStream

/**
 * Opens [uri] with nothing left of what was in it. The default mode may leave the end of a longer
 * file in place, which ruins a backup and leaves old keys in an export. Some storage apps know only
 * the default mode.
 */
@Suppress("SwallowedException")
internal fun ContentResolver.openToReplace(uri: Uri): OutputStream? =
    try {
        openOutputStream(uri, "wt")
    } catch (e: FileNotFoundException) {
        openOutputStream(uri)
    } catch (e: IllegalArgumentException) {
        openOutputStream(uri)
    }
