package com.galmerom.voicenotebook.domain

import java.time.Instant

fun appendTranscript(existing: String, addition: String, at: Instant): String {
    val extra = addition.trim()
    if (extra.isEmpty()) return existing
    val base = existing.trimEnd()
    if (base.isEmpty()) return extra
    return base + "\n\n— ${Times.format(at)} —\n\n" + extra
}
