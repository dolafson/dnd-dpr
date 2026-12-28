package com.vikinghelmet.dnd.dprapp

actual fun currentThreadName(): String = Thread.currentThread().name
