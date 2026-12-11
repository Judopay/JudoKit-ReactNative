const path = require('path');
const pkg = require('../package.json');

module.exports = {
  project: {
    ios: {
      // This app uses Swift Package Manager (`npx react-native spm`), not
      // CocoaPods; ios/Podfile is a stub (see the comment in it).
      automaticPodsInstallation: false,
    },
  },
  dependencies: {
    // Link the library from the repo root, so the app builds against
    // ios/Package.swift exactly as it is in this checkout.
    [pkg.name]: {
      root: path.join(__dirname, '..'),
      platforms: {
        ios: {},
        android: null,
      },
    },
  },
};
