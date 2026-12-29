package com.responseapi.singbridge

object NativeCore {

    private var loaded = false

    fun init(cnCidrs: String, sink: NativeLogSink) {
        ensureLoaded()
        nativeInit(cnCidrs, sink)
    }

    fun convert(yaml: String, port: Int): String {
        ensureLoaded()
        return nativeConvert(yaml, port)
    }

    fun convertMany(subscriptions: String, port: Int): String {
        ensureLoaded()
        return nativeConvertMany(subscriptions, port)
    }

    fun ruleSet(): String {
        ensureLoaded()
        return nativeRuleSet()
    }

    @Synchronized
    private fun ensureLoaded() {
        if (!loaded) {
            System.loadLibrary("singbridge_core")
            loaded = true
        }
    }

    private external fun nativeInit(cnCidrs: String, sink: NativeLogSink)

    private external fun nativeConvert(yaml: String, port: Int): String

    private external fun nativeConvertMany(subscriptions: String, port: Int): String

    private external fun nativeRuleSet(): String
}
