//
//  JudoKitImports.h
//  JudoKitReactNative
//
//
//  Copyright (c) 2026 Alternative Payments Ltd
//
//  Permission is hereby granted, free of charge, to any person obtaining a copy
//  of this software and associated documentation files (the "Software"), to deal
//  in the Software without restriction, including without limitation the rights
//  to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
//  copies of the Software, and to permit persons to whom the Software is
//  furnished to do so, subject to the following conditions:
//
//  The above copyright notice and this permission notice shall be included in all
//  copies or substantial portions of the Software.
//
//  THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
//  IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
//  FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
//  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
//  LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
//  OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
//  SOFTWARE.

// Single place that imports JudoKit-iOS, so the bridge builds the same way
// with CocoaPods and with Swift Package Manager:
//   - CocoaPods (static libs) exposes headers under the pod name: <JudoKit-iOS/...>
//   - CocoaPods with use_frameworks! exposes the module name:      <JudoKit_iOS/...>
//   - SwiftPM puts JudoKit-iOS's flat Source/include/ on the header search path.

#import <Foundation/Foundation.h>
#import <UIKit/UIKit.h>

#if __has_include(<JudoKit-iOS/JudoKit_iOS.h>)
#import <JudoKit-iOS/JPError+Additions.h>
#import <JudoKit-iOS/JudoKit_iOS.h>
#elif __has_include(<JudoKit_iOS/JudoKit_iOS.h>)
#import <JudoKit_iOS/JPError+Additions.h>
#import <JudoKit_iOS/JudoKit_iOS.h>
#else
#import "JPError+Additions.h"
#import "JudoKit_iOS.h"
#endif
