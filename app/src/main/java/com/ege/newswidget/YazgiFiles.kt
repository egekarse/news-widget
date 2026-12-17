package com.ege.newswidget

/** The converted yazgı-tts-1 files on the models branch, with the SHA-256 the export printed. */
object YazgiFiles {
    const val PREFILL = "prefill-int8.onnx"
    const val STEP = "step-int8.onnx"
    const val HEAD = "head-int8.onnx"
    const val DECODER = "decoder-int8.onnx"
    /** About 150 MB in all. */
    const val MEGABYTES = 150
    val SUMS = mapOf(
        "decoder-int8.onnx" to "baf30b7520b6be84d73c69a7f6728a4385c3f59d282c3d745bb7e95c02b6bebd",
        "head-int8.onnx" to "32617be037dc8d04397cb6a0b722bf353588d57fc294c362bc417bb518173809",
        "prefill-int8.onnx" to "50086e26775d380f79c1639e7c492b0639d64cc91c9d02052e0b760ec3d801d8",
        "step-int8.onnx" to "581dc58da4ba0947fc3ded084a2720d0722d5ce164031d05991c4e0af50c8370",
        "yazgi.json" to "78448b48276cfd0d50ba4a7059297f64a266159bde5160d0fd65789007b15c0a",
        "voices/female-01.bin" to "3b6939fbbfaf2c64448122bfd5538a93367eb58e17a7f8bda48ebc7936802c88",
        "voices/female-02.bin" to "5027d5bf87fd0bf9dd46951939ab04beb0051eae34590a931c316e812172587a",
        "voices/female-03.bin" to "e8b78feed48de4efdba08fc9d63faa2f1d581ca92090c5e40439b793d8cc6135",
        "voices/female-04.bin" to "e3d78481e8be21277c4a6007bfb6292cdbef5294cd34d058d7f0b7d1023b40fd",
        "voices/male-01.bin" to "277a679b8d8c1781ebbb92a83e633aed86fccdf5dfa3db9a074597ba85be7f0d",
        "voices/male-02.bin" to "83bed966e223c0eda4d216e8d1b981d145992ed15cf95b002af520f3ad78aac8",
        "voices/male-03.bin" to "c0d30c9e1c3efef3a991e0ee6c67ad6a7a639a7aa3a415f851d05488b666c4dd",
        "voices/male-04.bin" to "5479bf2782a92a8b22079df09d1c5ea7c8cf633ef5913b677ed6b528d2e988ab",
    )
}
