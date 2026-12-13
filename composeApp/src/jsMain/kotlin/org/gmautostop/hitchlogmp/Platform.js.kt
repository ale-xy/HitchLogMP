package org.gmautostop.hitchlogmp

import androidx.compose.runtime.Composable
import kotlinx.browser.window
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag

class JSPlatform: Platform {
    override val name: String = "Web with Kotlin/JS"
}

actual fun getPlatform(): Platform = JSPlatform()

actual fun formatDateLocale(date: LocalDate, includeWeekday: Boolean): String {
    // Extract Kotlin properties first, then pass to JS
    val year = date.year
    val month = date.month.number - 1  // JS months are 0-indexed
    val day = date.day
    
    // Create JS Date with extracted values
    val jsDate = js("new Date(year, month, day)")
    val formatter = js("new Intl.DateTimeFormat('default', { day: 'numeric', month: 'long', year: 'numeric', weekday: includeWeekday ? 'long' : undefined })")
    return formatter.format(jsDate) as String
}

actual fun shareFile(content: String, mimeType: String, fileName: String) {
    val blob = Blob(arrayOf(content), BlobPropertyBag(type = mimeType))
    
    // On iOS, use native share sheet; on desktop, direct download
    val isIOS = js("(/iPad|iPhone|iPod/.test(navigator.userAgent))") as Boolean
    if (isIOS && js("navigator.share") != null) {
        val file = js("new File([blob], fileName, { type: mimeType })")
        js("navigator.share({ files: [file] })")
            .catch { error: dynamic ->
                console.log("Share failed, falling back to download", error)
                downloadBlob(blob, fileName)
            }
    } else {
        downloadBlob(blob, fileName)
    }
}

actual fun shareFileBytes(content: ByteArray, mimeType: String, fileName: String) {
    val blob = Blob(arrayOf(content), BlobPropertyBag(type = mimeType))
    
    // On iOS, use native share sheet; on desktop, direct download
    val isIOS = js("(/iPad|iPhone|iPod/.test(navigator.userAgent))") as Boolean
    if (isIOS && js("navigator.share") != null) {
        val file = js("new File([blob], fileName, { type: mimeType })")
        js("navigator.share({ files: [file] })")
            .catch { error: dynamic ->
                console.log("Share failed, falling back to download", error)
                downloadBlob(blob, fileName)
            }
    } else {
        downloadBlob(blob, fileName)
    }
}

private fun downloadBlob(blob: Blob, fileName: String) {
    val url = URL.createObjectURL(blob)
    val a = window.document.createElement("a") as org.w3c.dom.HTMLAnchorElement
    a.href = url
    a.download = fileName
    window.document.body?.appendChild(a)
    a.click()
    window.document.body?.removeChild(a)
    URL.revokeObjectURL(url)
}

actual fun isGoogleAuthUiSupported(): Boolean = false

actual fun shareText(text: String): Boolean {
    if (js("typeof navigator.share") != "function") {
        window.navigator.asDynamic().clipboard?.writeText(text)
        return false
    }
    val data = js("({})")
    data.text = text
    window.navigator.asDynamic().share(data).catch { error: dynamic ->
        console.log("Share failed", error)
    }
    return true
}

actual fun getAppVersion(): String? = null

@Composable
actual fun androidx.compose.ui.Modifier.platformWindowInsetsPadding(): androidx.compose.ui.Modifier {
    // Web doesn't need window insets - return unmodified
    return this
}
