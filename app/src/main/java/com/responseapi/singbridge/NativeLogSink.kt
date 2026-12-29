package com.responseapi.singbridge

class NativeLogSink {
    fun log(message: String) {
        AppLog.add(message)
    }
}
