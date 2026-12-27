package com.ege.newswidget

/** The converted yazgı-tts-1 files in gozet-sesler (duru/), with the SHA-256 the export printed. */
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
        "voices/female-04.bin" to "e3d78481e8be21277c4a6007bfb6292cdbef5294cd34d058d7f0b7d1023b40fd",
    )
}
