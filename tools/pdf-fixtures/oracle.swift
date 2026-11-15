import Foundation
import PDFKit

// Writes, for each PDF given, oracle/<name>.pdfkit.txt: the text PDFKit reads, pages separated by a form feed
let outDir = CommandLine.arguments[1]
for path in CommandLine.arguments.dropFirst(2) {
    let name = URL(fileURLWithPath: path).deletingPathExtension().lastPathComponent
    let document = PDFDocument(url: URL(fileURLWithPath: path))!
    var pages: [String] = []
    for index in 0..<document.pageCount { pages.append((document.page(at: index)?.string ?? "").trimmingCharacters(in: .whitespacesAndNewlines)) }
    try! pages.joined(separator: "\u{0C}").write(toFile: outDir + "/" + name + ".pdfkit.txt", atomically: true, encoding: .utf8)
}
