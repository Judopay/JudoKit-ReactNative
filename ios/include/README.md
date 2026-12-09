# ios/include

Public-headers directory for the Swift Package Manager target (`ios/Package.swift`).

It is intentionally empty of headers: the bridge has no public Objective-C API
(React Native looks the TurboModule up by class name), so nothing needs to be
exported to dependents. SwiftPM requires the directory to exist, and pointing
`publicHeadersPath` at `ios/` itself would make SwiftPM treat
`JudoKitReactNative.h` as an umbrella header and reject the sibling folders.
