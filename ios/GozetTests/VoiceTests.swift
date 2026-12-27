import AVFoundation
import XCTest

/// Android's TurkishText.kt: what the natural voices are given to read.
final class VoiceTests: XCTestCase {
    func testNumbersDatesAndMoneyBecomeWords() {
        for (written, said) in [
            ("17.12.2026", "on yedi aralık iki bin yirmi altı"), ("14:30", "on dört otuz"), ("09:05", "dokuz sıfır beş"),
            ("%5,5", "yüzde beş virgül beş"), ("1.250.000 TL", "bir milyon iki yüz elli bin lira"), ("$100", "yüz dolar"),
            ("3. toplantı", "üçüncü toplantı"), ("2026'da", "iki bin yirmi altıda"), ("3-5 gün", "üç beş gün"), ("10 km/s", "on kilometre hız"),
            ("THY'nin", "te he yenin"), ("NATO", "NATO"), ("Trump'ın", "Tramp'ın"), ("Prof. Yılmaz", "profesör Yılmaz"), ("1000", "bin"),
        ] { XCTAssertEqual(TurkishText.spoken(written), said, written) }
        XCTAssertEqual(TurkishText.alphabet("Işık, İzmir'e “geldi”!", Set(" ,!'abcçdefgğhıijklmnoöprsştuüvyz")), "ışık, izmir'e geldi !")
    }

    func testPiecesAreWholeSentencesAndTheFirstIsShort() {
        let text = (1...12).map { "Cümle \($0) burada bitiyor ve ardından yenisi geliyor." }.joined(separator: " ")
        let pieces = TurkishText.pieces(text)
        XCTAssertEqual(pieces.joined(separator: " "), text)
        XCTAssertLessThanOrEqual(pieces[0].count, 130)
        XCTAssertTrue(pieces.allSatisfy { $0.hasSuffix(".") && $0.count <= 260 })
        let long = String(repeating: "kelime ", count: 90) + "son."
        XCTAssertTrue(TurkishText.pieces(long).allSatisfy { $0.count <= 260 })
        XCTAssertEqual(TurkishText.chunks("kısa bir cümle").first?.text, "kısa bir cümle.")
    }

    func testAStoryIsReadWithoutItsHeadline() {
        let title = "Son dakika: Köprü trafiğe açıldı."
        XCTAssertEqual(ReadAloud.paragraphs(title: title, ["Köprü bu sabah açıldı.", " ", "Geçiş ücretsiz."]), ["Köprü bu sabah açıldı.", "Geçiş ücretsiz."])
        XCTAssertEqual(ReadAloud.paragraphs(title: title, ["Köprü trafiğe açıldı", "Geçiş ücretsiz."]), ["Geçiş ücretsiz."])
        XCTAssertEqual(ReadAloud.paragraphs(title: title, []), ["Köprü trafiğe açıldı."])
        XCTAssertEqual(ReadAloud.paragraphs(title: title, ["  "]), ["Köprü trafiğe açıldı."])
    }

    /// Prints how long the phone's voice takes at each rate, so the player's speeds mean what they say.
    @MainActor func testThePhonesVoiceKeepsTheSpeeds() async throws {
        guard let voice = AVSpeechSynthesisVoice(language: "tr-TR") else { throw XCTSkip("no Turkish voice") }
        var seconds: [Float: Double] = [:]
        for rate: Float in [0.5, 0.15, 0.3, 0.541, 0.5825, 0.624, 0.665] {
            let synth = AVSpeechSynthesizer()
            let u = AVSpeechUtterance(string: "Merkez Bankası bugün politika faizini sabit tuttu. Karar piyasalarda beklentilere uygun karşılandı ve ekonomistler indirimin şubatta gelebileceğini söyledi.")
            u.voice = voice
            u.rate = rate
            let total: Double = await withCheckedContinuation { done in
                var sum = 0.0, over = false
                synth.write(u) { b in
                    guard let b = b as? AVAudioPCMBuffer, !over else { return }
                    if b.frameLength == 0 { over = true; done.resume(returning: sum) } else { sum += Double(b.frameLength) / b.format.sampleRate }
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 60) { if !over { over = true; done.resume(returning: -1) } }
            }
            seconds[rate] = total
        }
        let normal = seconds[0.5] ?? 0
        print("REPLAY voice rates " + seconds.sorted { $0.key < $1.key }.map { "\($0.key)=\(String(format: "%.2f", normal / $0.value))x" }.joined(separator: " ") + " normal \(normal) s " + seconds.values.map { String(format: "%.1f", $0) }.joined(separator: " "))
    }
}
