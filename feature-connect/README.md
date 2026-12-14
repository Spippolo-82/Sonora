# :feature-connect

Sonora Connect as a Sonora v3 feature module: linking this device with the user's other Sonora devices.

- `installConnect(features, extensions, transport, settings, stayReachable)` is called by the platform shells with a `SonoraConnect` transport. It installs `ConnectFeature` (from `:core-spi`) and registers:
  - The Connect page, a `SettingsSectionSlot` with id `connect`, which the shell shows as its Connect section.
  - The pairing confirmation, an `OverlaySlot` with id `connect.pairing`.
  - The linked and nearby devices in the Devices sheet, a `DevicesSheetSlot` with id `connect.devices`.
- `SonoraConnect` (`jvmShared`, Android and desktop) is the transport: UDP beacons and TCP links on port 45819 (`LanNetwork`), ECDH pairing checked by emoji or a QR proof (`Pairing`, `LinkPairing`), AES-GCM sealing (`ConnectCrypto`), and an ntfy relay for devices on other networks, link codes and listening rooms (`RelayChannel`, `NtfyRelay`). iOS has no transport yet.
- Hand-off and remote control go through `PlaybackControl` (`handoffQueue`, `playHandoff`, `togglePlay`…); the queue's wire format is the shell's.
- Other features and the shell use the link through `ConnectFeature`: `request` to a paired device, `handle` for a message type, `room` for a listening room. Their sections on the Connect page are `ConnectSectionSlot`s (the shell registers listening rooms, the server queue and history sync this way).
- Isolation: it depends only on `:core-model`, `:core-spi`, `:core-design`, `:settings` and the base libraries, never on `:commonUi` or a `:source-*` module.
- Strings live in this module's compose-resources (English and Italian). Error code E93001 keeps its site here (`ConnectErrors`).
