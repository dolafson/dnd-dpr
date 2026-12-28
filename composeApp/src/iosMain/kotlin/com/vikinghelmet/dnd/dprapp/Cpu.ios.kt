package com.vikinghelmet.dnd.dprapp

import platform.Foundation.NSProcessInfo

actual fun availableCores(): Int = NSProcessInfo.processInfo.activeProcessorCount.toInt()
