package com.retrobit.app.data.external

import android.net.Uri
import java.io.File
import java.io.IOException

/** Validate before any provider query. Legacy file managers share raw public paths.
 * Resolve symlinks first and pass only the checked path to downstream readers. */
internal fun safeImportUri(uri: Uri, packageName: String): Uri? = when (uri.scheme) {
    "content" -> {
        val authority = uri.authority.orEmpty().substringAfterLast('@')
        uri.takeIf { authority.isNotBlank() && !authority.equals("$packageName.files", ignoreCase = true) }
    }
    "file" -> try {
        val file = uri.path?.takeIf { uri.authority.isNullOrEmpty() && it.startsWith('/') }
            ?.let { File(it).canonicalFile }
        if (file != null && isPublicImportPath(file.path) && file.isFile) Uri.fromFile(file) else null
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
    else -> null
}

internal fun isPublicImportPath(canonicalPath: String): Boolean =
    (canonicalPath.startsWith("/storage/") || canonicalPath.startsWith("/mnt/media_rw/") ||
        canonicalPath.startsWith("/mnt/usb_storage/") || canonicalPath.startsWith("/mnt/sdcard/")) &&
        !canonicalPath.contains("/Android/data/", ignoreCase = true) &&
        !canonicalPath.contains("/Android/obb/", ignoreCase = true)
