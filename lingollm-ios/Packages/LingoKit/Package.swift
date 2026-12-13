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
    dependencies: [
        // the tutor of the guided topics (TutorView): Rive's runtime draws avatars/tutor.riv of the web app
        .package(url: "https://github.com/rive-app/rive-ios", exact: "6.32.0"),
    ],
    targets: [
        .target(name: "LingoClient"),
        .target(name: "LingoApp", dependencies: ["LingoClient", .product(name: "RiveRuntime", package: "rive-ios")],
                resources: [.copy("Resources/tutor.riv")]),
        .testTarget(name: "LingoClientTests", dependencies: ["LingoClient"]),
        .testTarget(name: "LingoAppTests", dependencies: ["LingoApp", "LingoClient"]),
    ]
)
