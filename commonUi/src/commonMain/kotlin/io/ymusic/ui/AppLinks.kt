package io.ymusic.ui

import io.ymusic.remoteconfig.RemoteConfigData

/** The app's links and contact address: the remote config's value when it sends one, else the built-in one. */
internal class AppLinks(config: RemoteConfigData?) {
    val website: String = config?.features?.websiteUrl ?: "https://github.com/Spippolo-82/sonora"
    val telegram: String = config?.features?.telegramUrl ?: ""

    /** Empty: Sonora takes feedback on GitHub only. */
    val feedbackEmail: String = config?.features?.feedbackEmail ?: ""
    val feedbackIssue: String = config?.features?.feedbackIssueUrl ?: "https://github.com/Spippolo-82/sonora/issues/new"
    val sourceCode: String = config?.features?.sourceCodeUrl ?: "https://github.com/Spippolo-82/sonora"
    val terms: String = config?.features?.termsUrl ?: "https://github.com/Spippolo-82/sonora/blob/main/TERMS.md"
    val changelog: String = config?.features?.changelogUrl ?: "https://github.com/Spippolo-82/sonora/releases"
}
