// swift-tools-version: 6.0
import PackageDescription

// The iOS app of LingoLLM: `LingoClient` is the server's HTTP API (pairing, study, lessons), the offline queue of answers and
// the logic of a study session; `LingoApp` the SwiftUI app on it. Both build and are tested on the Mac with `swift test`.
let package = Package(
    name: "LingoKit",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "LingoClient", targets: ["LingoClient"]),
        .library(name: "LingoApp", targets: ["LingoApp"]),
    ],
    targets: [
        .target(name: "LingoClient"),
        .target(name: "LingoApp", dependencies: ["LingoClient"]),
        .testTarget(name: "LingoClientTests", dependencies: ["LingoClient"]),
        .testTarget(name: "LingoAppTests", dependencies: ["LingoApp", "LingoClient"]),
    ]
)
