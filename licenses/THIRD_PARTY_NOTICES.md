# Third-party notices

## Termux terminal libraries
Pocket APK Studio Phase 1 uses the official Termux `terminal-view` library (version 0.118.3) and its transitive `terminal-emulator` library. These terminal UI/emulator components are licensed under Apache License 2.0 as stated by the upstream Termux project. The upstream Termux application itself is GPL-3.0-only; this Phase 1 integration does not copy or embed the Termux application or its GPL-licensed `termux-shared` library.

Upstream: https://github.com/termux/termux-app
Version: 0.118.3

The embedded Phase 1 shell currently invokes Android `/system/bin/sh` in Pocket APK Studio's private app directory. It is not yet the Termux bootstrap, package manager, or Ubuntu environment. Those require a custom-package-name bootstrap built for `com.pocketapkstudio`, as documented by upstream Termux.

Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0
GPL-3.0-only upstream app license: https://www.gnu.org/licenses/gpl-3.0.html
