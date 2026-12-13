package com.simorgh

interface AppLifecycleProvider {
  var isAppInForeground: Boolean
}

class SimorghLifecycleProvider : AppLifecycleProvider {
  private var _isAppInForeground = false

  override var isAppInForeground: Boolean
    get() = _isAppInForeground
    set(value) {
      _isAppInForeground = value
    }
}


