package com.sanobld.suite.files.data

/**
 * The identifiers of the app at Google and Microsoft. They name the app, they open no account: each person still signs
 * in on the page of the service. Left empty, the app asks for them once (Settings, Cloud).
 */
object CloudIds {
    const val GOOGLE = ""
    /** Google gives one to installed apps too, and does not count it as a secret for them. */
    const val GOOGLE_SECRET = ""
    const val MICROSOFT = ""
}
