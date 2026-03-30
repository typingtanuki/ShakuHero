package com.shaku.hero.data

expect object FileBytesReader {
  fun readBytes(path: String): ByteArray
}
