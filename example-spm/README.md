# JudoKit React Native: Swift Package Manager sample app

A minimal iOS app that uses `judokit-react-native` through **Swift Package Manager** instead of CocoaPods. Use it to check that the SPM integration builds and runs. The full feature showcase is the CocoaPods app in [`../example`](../example).

The app links the library from this repo's root (see `react-native.config.js`), so it always builds against the `ios/Package.swift` and native sources in your checkout. Its only native dependency is `judokit-react-native`.

## Run it

From the repo root:

```sh
yarn install                 # installs all workspaces
yarn example-spm spm         # sets up / refreshes the Swift packages (React Native xcframeworks, codegen, autolinking)
yarn example-spm start       # Metro, in its own terminal
yarn example-spm ios         # or open example-spm/ios/JudoKitReactNativeExampleSPM.xcodeproj in Xcode
```

Open the **`.xcodeproj`**: there is no `.xcworkspace`, because there are no Pods. The first build downloads JudoKit-iOS, Judo3DS2, TrustKit and RavelinEncrypt from GitHub.

On launch, the green **"Native module linked via SwiftPM"** banner confirms the TurboModule was linked. Enter your sandbox **token** and **secret** (or a **payment session**) and **Judo ID**, then try:

| Button | What it checks |
| --- | --- |
| Card payment / Card pre-auth | JudoKit-iOS card-entry UI, its resource bundle, the API and 3DS2 (Judo3DS2) |
| Payment methods screen | Payment-method UI and saved cards |
| Apple Pay available? | A round trip to native without UI |
| Apple Pay payment | PassKit integration (needs a real merchant ID and a device or simulator wallet) |

The result, or the error message, is shown below the buttons.

## How it differs from a CocoaPods app

- There are no Pods. React Native's SwiftPM support (`npx react-native spm`) added local package references, a `ReactNativeSPM/` folder and a **Sync SPM Autolinking** build phase to the Xcode project. These are committed. Everything it generates goes into `ios/build/` (git-ignored).
- `ios/Podfile` is a stub that refuses `pod install`. It exists only because `@react-native-community/cli` uses a Podfile to locate the iOS project.
- Adding or removing a native dependency doesn't need `pod install`. Run `yarn example-spm spm` again, or just build: the Sync phase picks it up.

## Troubleshooting

- **"Missing package product" / stale packages:** run `yarn example-spm spm`, then in Xcode *File ▸ Packages ▸ Reset Package Caches*.
- **"Package.swift is missing for library …":** a native dependency without SPM support was added. Only add libraries that ship a `Package.swift`.
