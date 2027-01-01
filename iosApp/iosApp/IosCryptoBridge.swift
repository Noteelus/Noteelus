import Foundation
import CryptoKit
import CommonCrypto
import ComposeApp

final class IosCryptoBridge: NSObject, CryptoIosNativeCryptoBridge {

    func sealAesGcm(key: Data, nonce: Data, associatedData: Data, plaintext: Data) -> Data? {
        guard key.count == 32, nonce.count == 12 else { return nil }
        do {
            let gcmNonce = try AES.GCM.Nonce(data: nonce)
            let box = try AES.GCM.seal(
                plaintext,
                using: SymmetricKey(data: key),
                nonce: gcmNonce,
                authenticating: associatedData
            )
            var out = Data(capacity: box.ciphertext.count + box.tag.count)
            out.append(box.ciphertext)
            out.append(box.tag)
            return out
        } catch {
            return nil
        }
    }

    func openAesGcm(key: Data, nonce: Data, associatedData: Data, ciphertextAndTag: Data) -> Data? {
        guard key.count == 32, nonce.count == 12, ciphertextAndTag.count >= 16 else { return nil }
        do {
            let gcmNonce = try AES.GCM.Nonce(data: nonce)
            let split = ciphertextAndTag.count - 16
            let ciphertext = ciphertextAndTag.prefix(split)
            let tag = ciphertextAndTag.suffix(16)
            let box = try AES.GCM.SealedBox(nonce: gcmNonce, ciphertext: ciphertext, tag: tag)
            return try AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: associatedData)
        } catch {
            return nil
        }
    }

    func pbkdf2HmacSha256(password: Data, salt: Data, iterations: Int32, length: Int32) -> Data? {
        guard iterations >= 1, length >= 1 else { return nil }
        var out = Data(count: Int(length))
        let status = out.withUnsafeMutableBytes { outBuf -> Int32 in
            guard let outPtr = outBuf.bindMemory(to: UInt8.self).baseAddress else {
                return Int32(kCCParamError)
            }
            var zeroByte: Int8 = 0
            var zeroSalt: UInt8 = 0
            return withUnsafePointer(to: &zeroByte) { zeroPwdPtr in
                withUnsafePointer(to: &zeroSalt) { zeroSaltPtr in
                    password.withUnsafeBytes { pwdBuf -> Int32 in
                        let pwdPtr = pwdBuf.bindMemory(to: Int8.self).baseAddress ?? zeroPwdPtr
                        return salt.withUnsafeBytes { saltBuf -> Int32 in
                            let saltPtr = saltBuf.bindMemory(to: UInt8.self).baseAddress ?? zeroSaltPtr
                            return CCKeyDerivationPBKDF(
                                CCPBKDFAlgorithm(kCCPBKDF2),
                                pwdPtr,
                                password.count,
                                saltPtr,
                                salt.count,
                                CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256),
                                UInt32(iterations),
                                outPtr,
                                Int(length)
                            )
                        }
                    }
                }
            }
        }
        return status == kCCSuccess ? out : nil
    }
}
