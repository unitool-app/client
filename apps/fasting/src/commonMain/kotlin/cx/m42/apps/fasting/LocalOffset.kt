package cx.m42.apps.fasting

/** This device's offset from UTC at [epochMillis], daylight saving included. */
internal expect fun localUtcOffsetMillis(epochMillis: Long): Long
