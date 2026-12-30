import Foundation
import ComposeApp

#if canImport(Unrar)
import Unrar
#endif

#if canImport(SWCompression)
import SWCompression
#endif

final class IosComicArchiveBridge: NSObject, PlatformIosNativeComicArchiveBridge {

    func supportsFormat(formatExtension: String) -> Bool {
        switch formatExtension.lowercased() {
        case "cbr":
            #if canImport(Unrar)
            return true
            #else
            return false
            #endif
        case "cb7":
            #if canImport(SWCompression)
            return true
            #else
            return false
            #endif
        default:
            return false
        }
    }

    func openPath(path: String, formatExtension: String) -> (any PlatformIosNativeComicArchiveHandle)? {
        switch formatExtension.lowercased() {
        case "cbr":
            #if canImport(Unrar)
            return try? UnrarComicHandle(fileURL: URL(fileURLWithPath: path), tempURLToCleanup: nil)
            #else
            return nil
            #endif
        case "cb7":
            #if canImport(SWCompression)
            guard let data = try? Data(contentsOf: URL(fileURLWithPath: path), options: .mappedIfSafe) else {
                return nil
            }
            return try? SevenZipComicHandle(data: data)
            #else
            return nil
            #endif
        default:
            return nil
        }
    }

    func openData(data: Data, formatExtension: String) -> (any PlatformIosNativeComicArchiveHandle)? {
        switch formatExtension.lowercased() {
        case "cbr":
            #if canImport(Unrar)
            let tmpDir = FileManager.default.temporaryDirectory
                .appendingPathComponent("noteelus-cbr-\(UUID().uuidString)", isDirectory: true)
            do {
                try FileManager.default.createDirectory(
                    at: tmpDir,
                    withIntermediateDirectories: true,
                    attributes: [.posixPermissions: 0o700]
                )
                let tmpFile = tmpDir.appendingPathComponent("archive.cbr")
                try data.write(to: tmpFile, options: [.atomic, .completeFileProtection])
                return try UnrarComicHandle(fileURL: tmpFile, tempURLToCleanup: tmpDir)
            } catch {
                try? FileManager.default.removeItem(at: tmpDir)
                return nil
            }
            #else
            return nil
            #endif
        case "cb7":
            #if canImport(SWCompression)
            return try? SevenZipComicHandle(data: data)
            #else
            return nil
            #endif
        default:
            return nil
        }
    }
}

#if canImport(Unrar)
private final class UnrarComicHandle: NSObject, PlatformIosNativeComicArchiveHandle {
    private let archive: Unrar.Archive
    private let entriesByPath: [String: Unrar.Entry]
    private let tempURLToCleanup: URL?
    let entryPaths: [String]

    init(fileURL: URL, tempURLToCleanup: URL?) throws {
        self.archive = try Unrar.Archive(fileURL: fileURL)
        self.tempURLToCleanup = tempURLToCleanup
        let allEntries = try archive.entries().filter { !$0.directory && !$0.encrypted }
        var map: [String: Unrar.Entry] = [:]
        var paths: [String] = []
        for entry in allEntries {
            map[entry.fileName] = entry
            paths.append(entry.fileName)
        }
        self.entriesByPath = map
        self.entryPaths = paths
        super.init()
    }

    func extractEntry(entryPath: String, maxBytes: Int32) -> Data? {
        guard let entry = entriesByPath[entryPath] else { return nil }
        if entry.uncompressedSize > UInt64(maxBytes) { return nil }
        return try? archive.extract(entry)
    }

    func close() {
        if let dir = tempURLToCleanup {
            try? FileManager.default.removeItem(at: dir)
        }
    }

    deinit {
        close()
    }
}
#endif

#if canImport(SWCompression)
private final class SevenZipComicHandle: NSObject, PlatformIosNativeComicArchiveHandle {
    private var entriesByPath: [String: Data]
    let entryPaths: [String]

    init(data: Data) throws {
        let entries = try SevenZipContainer.open(container: data)
        var map: [String: Data] = [:]
        var paths: [String] = []
        for entry in entries {
            guard entry.info.type == .regular, let payload = entry.data else { continue }
            map[entry.info.name] = payload
            paths.append(entry.info.name)
        }
        self.entriesByPath = map
        self.entryPaths = paths
        super.init()
    }

    func extractEntry(entryPath: String, maxBytes: Int32) -> Data? {
        guard let payload = entriesByPath[entryPath], payload.count <= Int(maxBytes) else {
            return nil
        }
        return payload
    }

    func close() {
        entriesByPath.removeAll()
    }
}
#endif
