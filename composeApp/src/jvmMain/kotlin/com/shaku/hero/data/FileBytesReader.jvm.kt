package com.shaku.hero.data

import java.io.File

actual object FileBytesReader {
  actual fun readBytes(path: String): ByteArray = File(path).readBytes()
}
