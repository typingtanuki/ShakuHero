package com.shaku.hero.data

interface NotationImageExportService {
  suspend fun exportPng(
    title: String,
    width: Int,
    height: Int,
    argbPixels: IntArray,
  ): Boolean
}
