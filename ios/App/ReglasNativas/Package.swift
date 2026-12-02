// swift-tools-version: 5.9
import PackageDescription

// The rules of the native code that decide what the app accepts: plain Foundation,
// so `swift test` runs them on the Mac, with no simulator and no device
let package = Package(
    name: "ReglasNativas",
    platforms: [.iOS("17.4"), .macOS(.v13)],
    products: [
        .library(name: "ReglasNativas", targets: ["ReglasNativas"])
    ],
    targets: [
        .target(name: "ReglasNativas"),
        .testTarget(name: "ReglasNativasTests", dependencies: ["ReglasNativas"])
    ]
)
