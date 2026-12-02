package net.kazuteru.litert_test.infrastructure.litertlm

/**
 * LLM（Gemma3 など）にメモを選ばせるときの、指示文の作り方と返答の読み取り方。
 *
 * メモの一覧に番号を付けて渡し、関連するメモの番号だけを答えさせる。
 * 小さなLLMは長い一覧を扱うのが苦手で、文脈の長さにも上限があるので、一覧は決まった件数ずつに分けて渡す。
 */
object LlmSearchPrompts {

    /** 1回の指示文に入れるメモの最大件数。これを超えるメモは、別の指示文に分けて渡す。 */
    const val MAX_MEMOS_PER_PROMPT = 20

    /** 指示文に入れるメモ本文の最大文字数。これを超えた部分は切り捨てる（文脈の長さの上限を超えないため）。 */
    const val MAX_MEMO_CHARS = 100

    /** 「関連するメモがない」ことを表す返答。 */
    private const val NONE = "なし"

    /**
     * 検索語 [query] に関連するメモを [memos] から選ばせる指示文を作る。
     * メモには1から順に番号を付ける（[parseNumbers] はこの番号を読み取る）。
     */
    fun prompt(query: String, memos: List<String>): String = buildString {
        appendLine("次の「メモ一覧」から、検索語「$query」に関連するメモをすべて選んでください。")
        appendLine("語句が一致するものだけでなく、意味・話題・カテゴリが関連するものも選んでください。")
        appendLine("例えば検索語「果物」には「りんごを買う」が関連します。")
        appendLine("回答は関連するメモの番号だけを半角カンマ区切りで出力し、説明は書かないでください。")
        appendLine("関連するメモがなければ「$NONE」とだけ出力してください。")
        appendLine()
        appendLine("メモ一覧:")
        memos.forEachIndexed { index, memo -> appendLine("${index + 1}. ${oneLine(memo)}") }
    }

    /**
     * LLMの返答 [reply] から、メモの番号（1始まり、[count] 以下）を拾い、0始まりの位置にして返す。
     * 考えている途中の文（<think>…</think>）は読み飛ばし、範囲外の数字（年など）は無視する。
     * 5桁以上の数字は、数に直すときにあふれないよう先に捨てる。全角の数字も読み取る。
     */
    fun parseNumbers(reply: String, count: Int): List<Int> =
        Regex("\\p{Nd}+").findAll(reply.replace(THINKING, ""))
            .filter { it.value.length <= 4 }
            .map { match -> match.value.fold(0) { acc, c -> acc * 10 + Character.digit(c, 10) } }
            .filter { it in 1..count }
            .map { it - 1 }
            .distinct()
            .toList()

    // 改行が入ると番号付きの行が崩れるので、空白の連続は1つの空白にまとめ、長すぎる本文は切り捨てる
    private fun oneLine(memo: String): String =
        memo.replace(WHITESPACE, " ").trim().take(MAX_MEMO_CHARS)

    private val THINKING = Regex("<think>.*?</think>", RegexOption.DOT_MATCHES_ALL)
    private val WHITESPACE = Regex("\\s+")
}
