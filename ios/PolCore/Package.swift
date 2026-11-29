// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "PolCore",
    platforms: [.iOS(.v16), .macOS(.v14)],
    products: [
        .library(name: "PolCore", targets: ["PolCore"]),
        .executable(name: "pol-vectors", targets: ["pol-vectors"]),
        .executable(name: "pol-central", targets: ["pol-central"]),
    ],
    targets: [
        // libopus 1.5.2 (BSD-3-Clause), vendored, floating point, no assembly.
        .target(name: "COpus", path: "Sources/COpus", publicHeadersPath: "include",
                cSettings: [.headerSearchPath("config"), .headerSearchPath("celt"), .headerSearchPath("silk"),
                            .headerSearchPath("silk/float"), .headerSearchPath("src"),
                            .define("HAVE_CONFIG_H")]),
        .target(name: "PolCore", dependencies: ["COpus"]),
        .executableTarget(name: "pol-vectors", dependencies: ["PolCore"]),
        // Mac test central; the embedded Info.plist carries the Bluetooth usage string TCC requires.
        .executableTarget(name: "pol-central", dependencies: ["PolCore"], exclude: ["Info.plist"],
                          linkerSettings: [.unsafeFlags(["-Xlinker", "-sectcreate", "-Xlinker", "__TEXT",
                                                         "-Xlinker", "__info_plist", "-Xlinker", "Sources/pol-central/Info.plist"])]),
        .testTarget(name: "PolCoreTests", dependencies: ["PolCore"],
                    resources: [.copy("vectors.json")]),
    ]
)
