package org.crux.data.ai.scribe

/** Stock phrases that make a text sound like nobody wrote it. They are taken out of what a model answers. */
internal val BannedAiTropes: Set<String> =
    setOf(
        "in today's fast-paced world",
        "let that sink in",
        "delve into",
        "delves into",
        "game-changer",
        "game changer",
        "buckle up",
        "it is crucial to remember",
        "a testament to",
        "unpack",
        "it's important to note",
        "revolutionary",
        "tapestry",
        "beacon",
        "foster",
        "synergy",
        "paradigm shift",
        "in a world where",
        "fast forward to",
        "masterclass",
        "at the end of the day",
        "let's be honest",
        "dive in",
        "dives in",
        "vital to note",
    )
