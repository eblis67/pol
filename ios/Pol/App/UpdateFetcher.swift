import Foundation
import PolCore

/// The update check's one network read (panel feature `updateCheck`, 1.4.2): the latest
/// published release of the project's GitHub repo. Unauthenticated, one request, nothing
/// sent but the ask itself. This is the app's only use of the internet, and it runs only
/// while the feature's switch is on — AppModel never calls it otherwise.
enum UpdateFetcher {
    static let latestReleaseURL = URL(string: "https://api.github.com/repos/eblis67/pol/releases/latest")!

    /// (version, release page) of the latest published release, or nil on any failure
    /// (offline, rate-limited, an answer that is not a release).
    static func fetchLatest() async -> (version: String, url: URL?)? {
        var req = URLRequest(url: latestReleaseURL)
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("Pol-iOS", forHTTPHeaderField: "User-Agent")
        req.timeoutInterval = 15
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              let latest = try? JSONDecoder().decode(Latest.self, from: data),
              UpdateCheck.parse(latest.tag_name) != nil else { return nil }
        let tag = latest.tag_name
        return (tag.hasPrefix("v") ? String(tag.dropFirst()) : tag, URL(string: latest.html_url))
    }

    private struct Latest: Decodable {
        let tag_name: String
        let html_url: String
    }
}
