# Contributing

Contributions are always welcome, no matter how large or small!

## Pre-requisites
Before you start make sure you have the following installed:
- [Node.js](https://nodejs.org/en/)
- [Yarn](https://yarnpkg.com/)
- [XCode](https://developer.apple.com/xcode/)
- [Android Studio](https://developer.android.com/studio)
- [Bundler](https://bundler.io/)
- [clang-format](https://clang.llvm.org/docs/ClangFormat.html)
- [ktlint](https://pinterest.github.io/ktlint/)

## Development workflow

This project is a monorepo managed using [Yarn workspaces](https://yarnpkg.com/features/workspaces). It contains the following packages:

- The library package in the root directory.
- An example app in the `example/` directory (CocoaPods on iOS).
- A minimal iOS app in the `example-spm/` directory that uses the library through Swift Package Manager.

To get started with the project, run `yarn` in the root directory to install the required dependencies for each package:

```sh
yarn
```

> Since the project relies on Yarn workspaces, you cannot use [`npm`](https://github.com/npm/cli) for development.

The [example app](/example/) demonstrates usage of the library. You need to run it to test any changes you make.

It is configured to use the local version of the library, so any changes you make to the library's source code will be reflected in the example app. Changes to the library's JavaScript code will be reflected in the example app without a rebuild, but native code changes will require a rebuild of the example app.

If you want to use Android Studio or XCode to edit the native code, you can open the `example/android` or `example/ios` directories respectively in those editors. To edit the Objective-C or Swift files, open `example/ios/JudoKitReactNativeExample.xcworkspace` in XCode and find the source files at `Pods > Development Pods > judokit-react-native`.

To edit the Java or Kotlin files, open `example/android` in Android studio and find the source files at `judokit-react-native` under `Android`.

You can use various commands from the root directory to work with the project.

To start the packager:

```sh
yarn example start
```

To run the example app on Android:

```sh
yarn example android
```

To run the example app on iOS:

```sh
yarn example ios
```

To check the Swift Package Manager integration (`ios/Package.swift`), run the SPM sample app. See [example-spm/README.md](/example-spm/README.md):

```sh
yarn example-spm spm
yarn example-spm ios
```

If you change native dependencies, keep `JudoKit-ReactNative.podspec` and `ios/Package.swift` in sync; `yarn lint` checks the JudoKit-iOS version, and that the Judo3DS2-iOS pin in `Package.swift` matches what JudoKit-iOS requires (read from `example/ios/Podfile.lock`, so run `pod install` there after bumping JudoKit-iOS). `scripts/spm-smoke-test.sh [react-native-version]` builds a fresh app against the packed library, as CI does.

Make sure your code passes TypeScript, ESLint, clang-format and ktlint. Run the following to verify:

```sh
# For JavaScript code
yarn typecheck
yarn lint

# For native iOS code
bundle exec scripts/clang_format.rb

#For native Android code
bundle exec scripts/ktlint_format.rb
```

To fix formatting errors, run the following:

```sh
# For JavaScript code
yarn lint --fix

# For native iOS code
bundle exec scripts/clang_format.rb format

#For native Android code
bundle exec scripts/ktlint_format.rb format
```

Remember to add tests for your change if possible. Run the unit tests by:

```sh
yarn test
```

### Commit message convention

We follow the [conventional commits specification](https://www.conventionalcommits.org/en) for our commit messages:

- `fix`: bug fixes, e.g. fix crash due to deprecated method.
- `feat`: new features, e.g. add new method to the module.
- `refactor`: code refactor, e.g. migrate from class components to hooks.
- `docs`: changes into documentation, e.g. add usage example for the module..
- `test`: adding or updating tests, e.g. add integration tests using detox.
- `chore`: tooling changes, e.g. change CI config.

Our pre-commit hooks verify that your commit message matches this format when committing.

### Linting and tests

[ESLint](https://eslint.org/), [Prettier](https://prettier.io/), [TypeScript](https://www.typescriptlang.org/), [clang-format](https://clang.llvm.org/docs/ClangFormat.html), [ktlint](https://pinterest.github.io/ktlint/)

We use [TypeScript](https://www.typescriptlang.org/) for type checking, [ESLint](https://eslint.org/) with [Prettier](https://prettier.io/), [clang-format](https://clang.llvm.org/docs/ClangFormat.html), [ktlint](https://pinterest.github.io/ktlint/)  for linting and formatting the code, and [Jest](https://jestjs.io/) for testing.

Our pre-commit hooks verify that the linter and tests pass when committing.

### Publishing to npm

To publish new versions, run the following:

```sh
yarn publish
```

### Scripts

The `package.json` file contains various scripts for common tasks:

- `yarn`: setup project by installing dependencies.
- `yarn typecheck`: type-check files with TypeScript.
- `yarn lint`: lint files with ESLint.
- `yarn test`: run unit tests with Jest.
- `yarn example start`: start the Metro server for the example app.
- `yarn example android`: run the example app on Android.
- `yarn example ios`: run the example app on iOS.

### Sending a pull request

When you're sending a pull request:

- Prefer small pull requests focused on one change.
- Verify that linters and tests are passing.
- Review the documentation to make sure it looks good.
- Follow the pull request template when opening a pull request.
- For pull requests that change the API or implementation, discuss with maintainers first by opening an issue.
