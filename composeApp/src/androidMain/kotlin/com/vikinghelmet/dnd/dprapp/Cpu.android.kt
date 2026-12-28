package com.vikinghelmet.dnd.dprapp

actual fun availableCores(): Int = Runtime.getRuntime().availableProcessors()
