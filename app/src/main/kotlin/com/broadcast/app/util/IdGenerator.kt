package com.broadcast.app.util

import java.util.UUID

object IdGenerator {
    fun newMessageId(): String = UUID.randomUUID().toString()
}
