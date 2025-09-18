# p2p-webrtc-command

Peer-to-peer Android prototype for transmitting remote control commands over the public internet without a central server. Two devices exchange a short WebRTC signaling blob out of band, establish a direct encrypted DataChannel, and send predefined control payloads (for example TV power or volume toggles).

## Features
- Peer-to-peer messaging via WebRTC DataChannel (no relay server required during runtime).
- ICE negotiation seeded with public STUN servers for NAT traversal.
- Manual signal bundle exchange (SDP + ICE + X25519 public key) that users can share through any side channel.
- End-to-end encryption using X25519 Diffie-Hellman, HKDF key derivation, and AES-GCM payload wrapping.
- Built-in command presets (`tv_power_toggle`, `tv_volume_up`, `tv_volume_down`, `tv_input_next`) with logging of sent and received events.
- ViewModel-managed connection state that enables command buttons only when the secure channel is live.

## Architecture
- `MainActivity` inflates command buttons from `RemoteCommands` and renders a RecyclerView log of command traffic.
- `MainViewModel` orchestrates WebRTC session lifecycle, encryption, command serialization, and exposes a hook (`handleIncomingCommand`) to execute received commands.
- `RtcClient` wraps the WebRTC PeerConnection/DataChannel stack and emits callbacks for signaling data, ICE status, and messages.
- `EncryptionManager` handles key pair generation, shared-secret derivation, and AES-GCM encryption and decryption.

## Manual Signaling Flow
1. Device A taps **Generate Offer** to produce a JSON blob (SDP, ICE candidates, public key).
2. Device A shares that blob with Device B via any medium (QR code, chat app, and so on).
3. Device B pastes the blob, the app applies the remote description, and automatically generates an answer bundle.
4. Device B sends its bundle back to Device A; after both sides paste the counterpart bundle, the encrypted DataChannel opens.
5. Once the channel is `OPEN`, the command buttons become enabled and payloads can be sent.

Each signaling bundle resembles:
```json
{
  "type": "offer",
  "sdp": "v=0...",
  "encryptionKey": "BASE64_X25519_PUBLIC_KEY",
  "iceCandidates": [
    {
      "sdpMid": "0",
      "sdpMLineIndex": 0,
      "candidate": "candidate:..."
    }
  ]
}
```

Command payloads are compact JSON packets such as:
```json
{
  "commandId": "tv_power_toggle",
  "payload": "toggle"
}
```

## Command Presets
- `tv_power_toggle` - Toggle the television power state.
- `tv_volume_up` - Increase the volume.
- `tv_volume_down` - Decrease the volume.
- `tv_input_next` - Cycle to the next input source.

Modify `RemoteCommandDefinitions.kt` to add or replace commands. Both peers must run matching command tables.

## Building and Running
1. Open the project in Android Studio (Giraffe or newer) with AGP 8.5+ and JDK 17 support, or generate a Gradle wrapper (`gradle wrapper`) and use the command line.
2. Sync dependencies; the project relies on `org.webrtc:google-webrtc:1.0.32006` and BouncyCastle crypto.
3. Build and install the `app` module on two Android devices (API 28+).
4. Follow the manual signaling flow above to establish the session and test command delivery.

## Testing
- Verify on the same LAN, then across different networks (for example Wi-Fi to LTE) to confirm NAT traversal.
- Symmetric NAT pairs may fail without a TURN server; see **Limitations**.
- Extend `handleIncomingCommand` with instrumentation to confirm the correct hardware integration (IR, Bluetooth, and so on).

## Security Notes
- Encryption keys are ephemeral per session; closing the app clears the shared secret.
- The manual signaling channel must be trusted because an attacker with the bundle could impersonate a peer.
- Consider adding mutual authentication (for example short authentication strings) for production use.

## Limitations and Next Steps
- No automatic peer discovery or signaling server; users must exchange JSON manually.
- No TURN relay; connections between strict symmetric NATs may fail.
- Command execution hook is a placeholder; integrate with your actual hardware control stack.
- Logs are kept in memory only; add persistence or remote auditing if required.

Contributions and adaptations are welcome. Update the command presets, UI, or signaling UX to match your deployment scenario.
