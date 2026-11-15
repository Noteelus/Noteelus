import Foundation
import CoreText
import CoreGraphics

// Makes PDFs with Apple's own Quartz producer: one column, two columns with a footer on every page.
let pageW: CGFloat = 595, pageH: CGFloat = 842

func font(_ name: String, _ size: CGFloat) -> CTFont { CTFontCreateWithName(name as CFString, size, nil) }

func attr(_ text: String, _ f: CTFont) -> NSAttributedString {
    NSAttributedString(string: text, attributes: [NSAttributedString.Key(kCTFontAttributeName as String): f])
}

func make(_ path: String, columns: Int, pages: [[(String, String, CGFloat)]], footer: Bool) {
    var box = CGRect(x: 0, y: 0, width: pageW, height: pageH)
    let url = URL(fileURLWithPath: path) as CFURL
    let ctx = CGContext(url, mediaBox: &box, nil)!
    for (index, page) in pages.enumerated() {
        ctx.beginPDFPage(nil)
        let body = NSMutableAttributedString()
        for (fontName, text, size) in page {
            body.append(attr(text, font(fontName, size)))
        }
        let margin: CGFloat = 60
        let gutter: CGFloat = 30
        let colW = (pageW - 2 * margin - CGFloat(columns - 1) * gutter) / CGFloat(columns)
        let setter = CTFramesetterCreateWithAttributedString(body)
        var start = 0
        for c in 0..<columns {
            let x = margin + CGFloat(c) * (colW + gutter)
            let rect = CGRect(x: x, y: 80, width: colW, height: pageH - 80 - 60)
            let frame = CTFramesetterCreateFrame(setter, CFRange(location: start, length: 0), CGPath(rect: rect, transform: nil), nil)
            CTFrameDraw(frame, ctx)
            start += CTFrameGetVisibleStringRange(frame).length
        }
        if footer {
            let line = CTLineCreateWithAttributedString(attr("Rapport trimestriel · page \(index + 1)", font("Helvetica", 9)))
            ctx.textPosition = CGPoint(x: margin, y: 40)
            CTLineDraw(line, ctx)
            let head = CTLineCreateWithAttributedString(attr("Association des jardins partagés", font("Helvetica-Oblique", 9)))
            ctx.textPosition = CGPoint(x: margin, y: pageH - 40)
            CTLineDraw(head, ctx)
        }
        ctx.endPDFPage()
    }
    ctx.closePDF()
}

let para1 = "Le jardin partagé a fêté sa troisième année. Les adhérents se retrouvent chaque samedi matin pour désherber, arroser et surtout échanger des graines. Cette année, la récolte de tomates a dépassé toutes les attentes, au point qu’il a fallu organiser une distribution aux voisins.\n"
let para2 = "Le budget reste modeste : l’essentiel des dépenses concerne l’eau, les outils et le petit matériel. La mairie a promis une subvention de 800 € pour l’installation d’un second récupérateur de pluie, ce qui réduirait la facture d’un tiers.\n"
let para3 = "Les projets pour l’hiver sont nombreux : construire un abri pour les outils, planter une haie d’arbustes à baies, et préparer le calendrier des semis de printemps avec les enfants de l’école voisine.\n"

make("quartz-1col.pdf", columns: 1, pages: [
    [("Helvetica-Bold", "Rapport du jardin partagé\n", 22), ("Helvetica", para1 + "\n", 12), ("Helvetica-Bold", "Les finances\n", 15), ("Times-Roman", para2 + "\n", 12), ("Times-Italic", "Une note importante : tout écart doit être signalé avant la fin du mois.\n", 12)],
    [("Helvetica-Bold", "Les projets\n", 15), ("Helvetica", para3 + "\n", 12), ("Helvetica", para1 + "\n", 12)],
], footer: true)

make("quartz-2col.pdf", columns: 2, pages: [
    [("Helvetica", para1 + "\n" + para2 + "\n" + para3 + "\n" + para1 + "\n" + para2 + "\n" + para3 + "\n" + para1 + "\n" + para2 + "\n", 11)],
    [("Helvetica", para3 + "\n" + para2 + "\n" + para1 + "\n" + para3 + "\n" + para2 + "\n" + para1 + "\n", 11)],
], footer: true)
