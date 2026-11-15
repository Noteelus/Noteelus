import Foundation
import CoreText
import CoreGraphics
import ImageIO

// A page with a title and a paragraph, a real JPEG drawn under them, a line of Cyrillic and Japanese
// (composite fonts) and a link annotation, all by Apple's Quartz producer.
let pageW: CGFloat = 595, pageH: CGFloat = 842

func font(_ name: String, _ size: CGFloat) -> CTFont { CTFontCreateWithName(name as CFString, size, nil) }

func attr(_ text: String, _ f: CTFont) -> NSAttributedString {
    NSAttributedString(string: text, attributes: [NSAttributedString.Key(kCTFontAttributeName as String): f])
}

func jpegImage() -> (CGImage, Data) {
    let w = 120, h = 80
    let ctx = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)!
    for x in 0..<w {
        ctx.setFillColor(CGColor(red: CGFloat(x) / CGFloat(w), green: 0.4, blue: 0.7, alpha: 1))
        ctx.fill(CGRect(x: x, y: 0, width: 1, height: h))
    }
    let image = ctx.makeImage()!
    let data = NSMutableData()
    let dest = CGImageDestinationCreateWithData(data, "public.jpeg" as CFString, 1, nil)!
    CGImageDestinationAddImage(dest, image, [kCGImageDestinationLossyCompressionQuality: 0.8] as CFDictionary)
    CGImageDestinationFinalize(dest)
    let source = CGImageSourceCreateWithData(data, nil)!
    return (CGImageSourceCreateImageAtIndex(source, 0, nil)!, data as Data)
}

var box = CGRect(x: 0, y: 0, width: pageW, height: pageH)
let ctx = CGContext(URL(fileURLWithPath: "quartz-mixed.pdf") as CFURL, mediaBox: &box, nil)!
ctx.beginPDFPage(nil)
let body = NSMutableAttributedString()
body.append(attr("Le jardin en images\n", font("Helvetica-Bold", 20)))
body.append(attr("Voici la photo du carré de salades, prise en mai, avant la première récolte. Le ciel était dégagé et la terre encore humide de la nuit.\n", font("Helvetica", 12)))
let frame = CTFramesetterCreateFrame(CTFramesetterCreateWithAttributedString(body), CFRange(location: 0, length: 0), CGPath(rect: CGRect(x: 60, y: 520, width: 475, height: 262), transform: nil), nil)
CTFrameDraw(frame, ctx)
let (image, jpeg) = jpegImage()
try! jpeg.write(to: URL(fileURLWithPath: "mixed-image.jpg"))
ctx.draw(image, in: CGRect(x: 60, y: 400, width: 180, height: 120))
let tail = NSMutableAttributedString()
tail.append(attr("Après la photo, la suite du texte continue ici, sous l’image.\n", font("Helvetica", 12)))
tail.append(attr("Привет, мир — 你好，世界 — こんにちは\n", font("HiraginoSans-W3", 12)))
let frame2 = CTFramesetterCreateFrame(CTFramesetterCreateWithAttributedString(tail), CFRange(location: 0, length: 0), CGPath(rect: CGRect(x: 60, y: 300, width: 475, height: 80), transform: nil), nil)
CTFrameDraw(frame2, ctx)
ctx.setURL(URL(string: "https://example.org/jardin")! as CFURL, for: CGRect(x: 60, y: 366, width: 150, height: 14))
ctx.endPDFPage()
ctx.closePDF()
