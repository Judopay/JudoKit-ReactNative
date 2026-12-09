require "json"

package = JSON.parse(File.read(File.join(__dir__, "package.json")))

Pod::Spec.new do |s|
  s.name         = "JudoKit-ReactNative"
  s.version      = package["version"]
  s.summary      = package["description"]
  s.homepage     = package["homepage"]
  s.license      = package["license"]
  s.authors      = package["author"]

  s.platforms    = { :ios => min_ios_version_supported }
  s.source       = { :git => "https://github.com/Judopay/JudoKit-ReactNative.git", :tag => "#{s.version}" }

  s.source_files = "ios/**/*.{h,m,mm}"
  # Keep in sync with ios/Package.swift (scripts/check-native-versions.js).
  s.dependency "JudoKit-iOS", "6.6.0"

  # Pulls in React Native / codegen dependencies and the New Architecture
  # build settings. Swift Package Manager consumers use ios/Package.swift instead.
  install_modules_dependencies(s)

  s.resource_bundles = { "JudoKit-ReactNative" => [ "ios/PrivacyInfo.xcprivacy" ] }
end
