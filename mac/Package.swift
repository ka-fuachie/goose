// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "Goose",
    platforms: [.macOS(.v15)],
    targets: [
        // The rules and everything the Mac knows, in Kotlin. ./gradlew :shared:assembleSharedReleaseXCFramework makes it.
        .binaryTarget(name: "Shared", path: "../shared/build/XCFrameworks/release/Shared.xcframework"),
        .executableTarget(
            name: "Goose", dependencies: ["Shared"],
            swiftSettings: [.swiftLanguageMode(.v5)],
            linkerSettings: [.linkedFramework("AppKit"), .linkedFramework("SwiftUI"), .linkedLibrary("sqlite3")]
        ),
    ]
)
