# Module pol-core

The Pol protocol for Kotlin and Java on any JVM 17 runtime and on Android: the pieces both ends of a Pol link
use, independent of the transport (Bluetooth LE, a socket, memory). Wire format: `protocol/PROTOCOL.md`.

A session: parse a [app.pol.core.PairingCode], run [app.pol.core.CentralHandshake] (client) against
[app.pol.core.PeripheralHandshake] (phone) over [app.pol.core.Record]s read with
[app.pol.core.RecordReader], then exchange [app.pol.core.Message]s and [app.pol.core.AudioFrame]s sealed by
[app.pol.core.SecureSession]. Guide and examples: `docs/SDK-kotlin.md`.

# Package app.pol.core

Framing ([app.pol.core.Record], [app.pol.core.RecordReader]), P-256 keys and the handshake, the AES-GCM
record layer, the control message envelope and its type names ([app.pol.core.T]), body types (SMS, contacts,
calls) and the audio frame.

# Package app.pol.audio

Voice codecs for 20 ms mono PCM16 frames: [app.pol.audio.OpusCodec] (Concentus, pure Java) and
[app.pol.audio.PcmuCodec] (G.711 µ-law), plus a linear resampler.
