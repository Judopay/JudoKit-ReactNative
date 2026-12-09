// swift-tools-version: 6.0
import PackageDescription

// Swift Package Manager support for React Native's SwiftPM autolinking
// (react-native >= 0.87, `npx react-native spm`). CocoaPods users are
// unaffected — see JudoKit-ReactNative.podspec.
//
// The "ReactNative" and "React-GeneratedCode" packages are not published
// packages: React Native's autolinker symlinks this directory to
//   <app>/ios/build/generated/autolinking/libs/JudokitReactNative
// and SwiftPM resolves the relative paths below from that symlink.
// Don't add this package to an Xcode project by hand.
//
// The name "JudokitReactNative" is what React Native derives from the npm name
// (judokit-react-native). React Native 0.87 always uses that derived name, and
// 0.88+ reads it from package.json#swiftpmConfig.name, so all three must match.

let package = Package(
    name: "JudokitReactNative",
    platforms: [.iOS(.v15)], // same floor as JudoKit-iOS; must not exceed the app's autolinking aggregate (15.0 on RN 0.87)
    products: [
        .library(name: "JudokitReactNative", targets: ["JudokitReactNative"]),
    ],
    dependencies: [
        .package(name: "ReactNative", path: "../../../../xcframeworks"),
        .package(name: "React-GeneratedCode", path: "../../../ios"),
        // Keep in sync with JudoKit-ReactNative.podspec (scripts/check-native-versions.js).
        .package(url: "https://github.com/Judopay/JudoKit-iOS", exact: "6.6.0"),
        // Imported directly by Wrappers/RNWrappers.m; must equal the pin JudoKit-iOS
        // uses (scripts/check-native-versions.js checks it).
        .package(url: "https://github.com/Judopay/Judo3DS2-iOS", exact: "2.0.0"),
    ],
    targets: [
        .target(
            name: "JudokitReactNative",
            dependencies: [
                .product(name: "ReactHeaders", package: "ReactNative"),
                .product(name: "ReactNativeHeaders", package: "ReactNative"),
                .product(name: "ReactNativeDependenciesHeaders", package: "ReactNative"),
                .product(name: "ReactAppHeaders", package: "React-GeneratedCode"),
                .product(name: "JudoKit_iOS", package: "JudoKit-iOS"),
                .product(name: "Judo3DS2_iOS", package: "Judo3DS2-iOS"),
            ],
            path: ".",
            exclude: ["include/README.md"],
            sources: ["JudoKitReactNative.mm", "Extensions", "Wrappers"],
            resources: [.copy("PrivacyInfo.xcprivacy")],
            // No public ObjC API (React Native finds the TurboModule by class
            // name), so the public-headers dir holds no headers — see
            // include/README.md. The bridge's own headers stay on the private
            // search paths below.
            publicHeadersPath: "include",
            cSettings: [
                .headerSearchPath("."),
                .headerSearchPath("Extensions"),
                .headerSearchPath("Wrappers"),
            ],
            cxxSettings: [
                .headerSearchPath("."),
                .headerSearchPath("Extensions"),
                .headerSearchPath("Wrappers"),
                // Match the prebuilt React.framework's config-gated C++ ABI.
                .define("DEBUG", .when(configuration: .debug)),
                .define("NDEBUG", .when(configuration: .release)),
            ],
            linkerSettings: [
                .linkedFramework("UIKit"),
                .linkedFramework("Foundation"),
                .linkedFramework("PassKit"),
            ]
        ),
    ],
    cxxLanguageStandard: .cxx20
)
