package com.vikinghelmet.dnd.dprapp

import platform.Foundation.NSThread

actual fun currentThreadName(): String {
    val thread = NSThread.currentThread
    if (thread.isMainThread) return "main"
    return thread.name?.takeIf { it.isNotEmpty() } ?: thread.description ?: "unknown"
}
