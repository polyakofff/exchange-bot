package org.example

import java.util.concurrent.atomic.AtomicBoolean

object FeatureFlags {
    val updateEnabled = AtomicBoolean(true)
}