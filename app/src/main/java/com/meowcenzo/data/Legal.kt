package com.meowcenzo.data

/** Terms shown on first launch and in Settings. Raise VERSION whenever the text changes, so users accept again. */
object Legal {
    const val VERSION = 1

    class Section(val title: String, val body: String)

    val sections = listOf(
        Section(
            "Licence",
            "Meowcenzo is licensed, not sold, under the Meowcenzo Personal Use License. " +
                    "You may use it on your own devices for personal, non-commercial purposes. " +
                    "You may not copy, modify, redistribute, sell or rebrand it, remove the author's credit, " +
                    "or use its name, logo or icon for another product.\n\n" +
                    "© 2026 Inzeik. All rights reserved."
        ),
        Section(
            "Your music",
            "Meowcenzo plays audio files stored on your device. You are responsible for having " +
                    "the right to use the music you play."
        ),
        Section(
            "Permissions",
            "Music and audio access is used to list the songs on your device. " +
                    "Notifications are used for playback controls. Neither is used for anything else."
        ),
        Section(
            "Privacy",
            "The app has no internet permission. It does not collect, upload or share personal data. " +
                    "Your playlists, likes and settings stay on your device."
        ),
        Section(
            "Third-party software",
            "Meowcenzo includes software from other authors, including the Symphonia audio decoder " +
                    "(MPL-2.0) and AndroidX libraries (Apache-2.0). They remain under their own licences. " +
                    "See THIRD_PARTY_NOTICES.md in the repository."
        ),
        Section(
            "No warranty",
            "Meowcenzo is provided as is, without warranty of any kind. The author is not liable " +
                    "for any loss or damage from using it."
        ),
        Section(
            "Changes",
            "These terms may change in a future version. You will be asked to accept them again if they do."
        ),
        Section("Contact", "github.com/inzeik/meowcenzo")
    )
}