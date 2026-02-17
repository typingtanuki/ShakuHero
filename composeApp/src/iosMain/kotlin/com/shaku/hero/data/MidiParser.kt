package com.shaku.hero.data

import platform.Foundation.NSData
import platform.Foundation.NSBundle

// Stub implementations for iOS

actual fun getMidiFilesFromResources(): List<String> {
    // Return an empty list or implement resource lookup if needed
    return emptyList()
}

actual fun readFileAsBytes(path: String): ByteArray {
    // Return an empty byte array or implement file reading if needed
    return ByteArray(0)
}
