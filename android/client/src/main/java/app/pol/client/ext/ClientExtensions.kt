package app.pol.client.ext

import app.pol.client.ClientApp
import app.pol.core.ext.EchoExtension
import app.pol.core.ext.FilesExtension
import app.pol.core.ext.PolExtension

/**
 * The extensions the Android client runs (protocol §7, docs/EXTENDING.md). Add yours here: ClientApp registers this
 * list, announces it in every sync and routes the Android phone's extension messages to it (main thread).
 *
 * `x.tether.files` derives its one-time keys from the live session's transcript hash, which the link hands out
 * per session (there is only ever one session here). The control panel (§5.4) switches the extension off
 * through the registry while the `files` feature is off.
 */
fun clientExtensions(app: ClientApp): List<PolExtension> = listOf(
    EchoExtension(),
    FilesExtension(keyMaterial = { app.link.transcriptHash() }),
)
