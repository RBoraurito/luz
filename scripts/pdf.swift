import Foundation
import PDFKit
import Vision

func fail(_ text: String) -> Never {
    FileHandle.standardError.write(Data((text + "\n").utf8))
    exit(1)
}

func scan(_ page: PDFPage) throws -> String {
    let rect = page.bounds(for: .mediaBox)
    guard rect.width > 0, rect.height > 0 else { return "" }
    let scale = 2400 / max(rect.width, rect.height)
    let preview = page.thumbnail(of: CGSize(width: rect.width * scale, height: rect.height * scale), for: .mediaBox)
    guard let image = preview.cgImage(forProposedRect: nil, context: nil, hints: nil) else { return "" }
    let request = VNRecognizeTextRequest()
    request.recognitionLevel = .accurate
    request.recognitionLanguages = ["es-ES", "en-US"]
    request.usesLanguageCorrection = true
    try VNImageRequestHandler(cgImage: image, options: [:]).perform([request])
    return (request.results ?? []).compactMap { $0.topCandidates(1).first?.string }.joined(separator: "\n")
}

let args = CommandLine.arguments
guard args.count > 1 else { fail("Usage: swift scripts/pdf.swift document.pdf [output-directory]") }
let input = URL(fileURLWithPath: args[1])
let folder = args.count > 2 ? URL(fileURLWithPath: args[2], isDirectory: true) : input.deletingLastPathComponent()
guard let pdf = PDFDocument(url: input), !pdf.isLocked, pdf.allowsCopying, pdf.pageCount > 0 else {
    fail("The PDF could not be opened or does not allow copying.")
}
let name = input.deletingPathExtension().lastPathComponent
var content = ""
var part = 1
func save() throws {
    let dest = folder.appendingPathComponent("\(name) - Luz \(part).txt")
    try Data(content.utf8).write(to: dest, options: .withoutOverwriting)
    print("Created \(dest.path)")
    part += 1
    content = ""
}
do {
    for n in 0..<pdf.pageCount {
        try autoreleasepool {
            guard let page = pdf.page(at: n) else { fail("Missing page \(n+1).") }
            var text = (page.string ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if text.count < 15 {
                print("Recognizing page \(n+1) of \(pdf.pageCount)…")
                let recognized = try scan(page)
                if recognized.count > text.count { text = recognized }
            }
            if text.isEmpty { print("Check page \(n+1). No text recognized."); return }
            text = text.replacingOccurrences(of: "-\n", with: "")
                .replacingOccurrences(of: #"(?<![.!?…:])\n(?=\p{Ll})"#, with: " ", options: .regularExpression)
            if content.utf16.count + text.utf16.count > 420000 && !content.isEmpty { try save() }
            content += text + "\n\n"
        }
    }
    if !content.isEmpty { try save() }
    if part == 1 { fail("The document has no readable text.") }
} catch { fail("Conversion failed. Check the input file and whether the destination already exists. \(error.localizedDescription)") }
