/**
 * Fails when the native SDK versions pinned by the CocoaPods podspec and the
 * Swift Package Manager manifest drift apart. Both channels must ship the
 * same JudoKit-iOS.
 *
 * ios/Package.swift also pins Judo3DS2-iOS directly (RNWrappers.m imports
 * it). That pin must equal the one JudoKit-iOS itself requires, or SwiftPM
 * can't resolve the graph in host apps. JudoKit-iOS's requirement is read
 * offline from example/ios/Podfile.lock, which records the dependencies of
 * the JudoKit-iOS version the podspec pins.
 */
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');
const escape = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

const podspec = read('JudoKit-ReactNative.podspec');
const manifest = read('ios/Package.swift');
const podfileLock = read('example/ios/Podfile.lock');

const errors = [];
const fail = (message) => errors.push(`check-native-versions: ${message}`);

const spmPin = (repo) =>
  manifest.match(
    new RegExp(
      `\\.package\\(\\s*url:\\s*"https://github\\.com/Judopay/${escape(
        repo
      )}"\\s*,\\s*exact:\\s*"([^"]+)"\\s*\\)`
    )
  )?.[1];

// JudoKit-iOS: podspec vs Package.swift.
const podVersion = podspec.match(
  /s\.dependency\s+["']JudoKit-iOS["']\s*,\s*["']([^"']+)["']/
)?.[1];
const spmVersion = spmPin('JudoKit-iOS');

if (!podVersion || !spmVersion) {
  fail(
    `could not find the JudoKit-iOS version (podspec: ${podVersion}, Package.swift: ${spmVersion}).`
  );
} else if (podVersion !== spmVersion) {
  fail(
    `JudoKit-iOS version mismatch — podspec pins ${podVersion}, ios/Package.swift pins ${spmVersion}.`
  );
}

// Judo3DS2-iOS: Package.swift vs what JudoKit-iOS requires (from Podfile.lock).
const spm3ds2 = spmPin('Judo3DS2-iOS');
const lockEntry = podfileLock.match(
  /^ {2}- JudoKit-iOS \(([^)]+)\):\n((?: {4}- .+\n)+)/m
);
const lockJudoKit = lockEntry?.[1];
const required3ds2 = lockEntry?.[2].match(
  /^ {4}- Judo3DS2_iOS \(= ([^)]+)\)$/m
)?.[1];

if (!spm3ds2) {
  fail('could not find the Judo3DS2-iOS version in ios/Package.swift.');
} else if (!lockJudoKit || !required3ds2) {
  fail(
    "could not find JudoKit-iOS's Judo3DS2_iOS requirement in example/ios/Podfile.lock."
  );
} else if (podVersion && lockJudoKit !== podVersion) {
  fail(
    `example/ios/Podfile.lock has JudoKit-iOS ${lockJudoKit} but the podspec pins ${podVersion}; run \`pod install\` in example/ios so the Judo3DS2-iOS pin can be checked.`
  );
} else if (spm3ds2 !== required3ds2) {
  fail(
    `Judo3DS2-iOS version mismatch — JudoKit-iOS ${lockJudoKit} requires ${required3ds2}, ios/Package.swift pins ${spm3ds2}.`
  );
}

if (errors.length > 0) {
  errors.forEach((e) => console.error(e));
  process.exit(1);
}

console.log(
  `check-native-versions: JudoKit-iOS ${podVersion} in both podspec and Package.swift; Judo3DS2-iOS ${spm3ds2} matches JudoKit-iOS.`
);
