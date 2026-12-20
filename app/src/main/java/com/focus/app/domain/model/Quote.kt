package com.focus.app.domain.model

/**
 * 引言条目（纯 Kotlin，无 Android / Compose 依赖）。
 *
 * @param text 正文（诗句分隔已折叠为换行）
 * @param byline 署名，预拼为 "— 作者, 篇名"
 */
data class Quote(val text: String, val byline: String)
