package org.gmautostop.hitchlogmp

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import platform.Foundation.NSCalendar
import platform.Foundation.NSData
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.UIKit.popoverPresentationController
import platform.UIKit.UIViewController

class IOSPlatform: Platform {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
}

actual fun getPlatform(): Platform = IOSPlatform()

actual fun formatDateLocale(date: LocalDate, includeWeekday: Boolean): String {
    val components = NSDateComponents().apply {
        year = date.year.toLong()
        month = date.month.number.toLong()
        day = date.day.toLong()
    }
    val nsDate = NSCalendar.currentCalendar.dateFromComponents(components)
        ?: return "${date.day}.${date.month.number}.${date.year}"
    return NSDateFormatter().apply {
        dateFormat = if (includeWeekday) "d MMMM yyyy, EEEE" else "d MMMM yyyy"
    }.stringFromDate(nsDate)
}

@OptIn(ExperimentalForeignApi::class)
actual fun shareFile(content: String, mimeType: String, fileName: String) {
    val filePath = NSTemporaryDirectory() + fileName
    val data = content.encodeToByteArray().toNSData()
    data.writeToFile(filePath, atomically = true)

    val url = NSURL.fileURLWithPath(filePath)
    val activityVC = UIActivityViewController(listOf(url), null)
    presentActivityVC(activityVC)
}

@OptIn(ExperimentalForeignApi::class)
actual fun shareFileBytes(content: ByteArray, mimeType: String, fileName: String) {
    val filePath = NSTemporaryDirectory() + fileName
    val data = content.toNSData()
    data.writeToFile(filePath, atomically = true)

    val url = NSURL.fileURLWithPath(filePath)
    val activityVC = UIActivityViewController(listOf(url), null)
    presentActivityVC(activityVC)
}

@OptIn(ExperimentalForeignApi::class)
private fun presentActivityVC(activityVC: UIActivityViewController) {
    val rootVC = UIApplication.sharedApplication.keyWindow?.rootViewController() ?: return
    // iPad requires popoverPresentationController.sourceView / sourceRect
    if (UIDevice.currentDevice.userInterfaceIdiom() == UIUserInterfaceIdiomPad) {
        val popover = activityVC.popoverPresentationController
        popover?.sourceView = rootVC.view
        popover?.sourceRect = rootVC.view.bounds
        popover?.permittedArrowDirections = 0uL // no arrow
    }
    rootVC.presentViewController(activityVC, animated = true, completion = null)
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData {
    return this.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = this.size.toULong())
    }
}

actual fun isGoogleAuthUiSupported(): Boolean = true

actual fun shareText(text: String): Boolean {
    val rootVC = UIApplication.sharedApplication.keyWindow?.rootViewController() ?: return false
    val activityVC = UIActivityViewController(listOf(text), null)
    presentActivityVC(activityVC)
    return true
}

actual fun getAppVersion(): String? = null

@Composable
actual fun androidx.compose.ui.Modifier.platformWindowInsetsPadding(): androidx.compose.ui.Modifier {
    return this.windowInsetsPadding(WindowInsets.safeDrawing)
}