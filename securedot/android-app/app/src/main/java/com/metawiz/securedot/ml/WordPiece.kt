package com.metawiz.securedot.ml

/** Cased BERT basic tokenizer and greedy WordPiece, as used in Phase 3. */
class WordPiece(private val vocab: Map<String, Int>) {
    private val split = Regex("""[\p{P}!-/:-@\[-\x60{-~\u4E00-\u9FFF]|[^\s\p{P}!-/:-@\[-\x60{-~\u4E00-\u9FFF]+""")
    private val unknown = vocab.getValue("[UNK]")

    fun ids(text: String): IntArray {
        val ids = IntArray(64) { vocab.getValue("[PAD]") }
        ids[0] = vocab.getValue("[CLS]")
        var pos = 1
        val cleaned = text.replace(Regex("""[\s\p{Zs}]"""), " ")
            .replace(Regex("""[\p{C}\uFFFD]"""), "")
        for (match in split.findAll(cleaned)) {
            val word = match.value
            val parts = mutableListOf<Int>()
            var start = 0
            if (word.length <= 100) while (start < word.length) {
                var end = word.length
                while (end > start) {
                    val token = (if (start == 0) "" else "##") + word.substring(start, end)
                    val value = vocab[token]
                    if (value != null) {
                        parts.add(value)
                        break
                    }
                    end--
                }
                if (end == start) break
                start = end
            }
            for (id in if (start == word.length) parts else listOf(unknown)) {
                if (pos < 63) ids[pos++] = id
            }
            if (pos == 63) break
        }
        ids[pos] = vocab.getValue("[SEP]")
        return ids
    }
}
