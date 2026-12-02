package net.kazuteru.litert_test.domain.search

import net.kazuteru.litert_test.domain.embedding.Embedding
import net.kazuteru.litert_test.domain.memo.Memo
import net.kazuteru.litert_test.domain.memo.MemoId

/**
 * どのメモを検索結果に含め、どう並べるかのルール（ドメインサービス）。
 */
object MemoSearchPolicy {

    /**
     * 検索結果に含める類似度の下限。これより低いメモは結果から外す（検索語をそのまま含むメモは除く）。
     *
     * embeddinggemma-2-740m と短いメモで実際に測って決めた値。無関係なメモでも類似度は
     * 約0.56〜0.69あり、関連するメモは約0.70〜0.82だったので、その境目にしている。
     */
    const val MIN_SIMILARITY = 0.70f

    /** 検索語をそのまま含むメモを、[memos] の順番のまま返す。モデルが使えないときの検索に使う。 */
    fun keywordMatches(query: SearchQuery, memos: List<Memo>): List<SearchHit> =
        memos.filter { it.content.contains(query.value) }.map { SearchHit(it, null) }

    /**
     * LLMが選んだメモ [picked] と、検索語をそのまま含むメモを、[memos] の順番のまま返す。
     * LLMは語句が一致するメモを見落とすことがあるので、部分一致のメモも結果に含める。
     * 文章を読んだ判断で選んでいるので、類似度は付かない（null）。
     */
    fun pickedOrMatching(query: SearchQuery, memos: List<Memo>, picked: List<Memo>): List<SearchHit> {
        val pickedIds = picked.mapTo(HashSet()) { it.id }
        return memos
            .filter { it.id in pickedIds || it.content.contains(query.value) }
            .map { SearchHit(it, null) }
    }

    /**
     * すべてのメモについて、検索語のベクトル [queryEmbedding] との類似度を求め、高い順に並べて返す。
     * [embeddings] にベクトルが無いメモ（まだベクトル化されていないもの）は類似度 null で最後に並ぶ。
     */
    fun score(
        queryEmbedding: Embedding,
        memos: List<Memo>,
        embeddings: Map<MemoId, Embedding>,
    ): List<SearchHit> =
        memos
            .map { memo -> SearchHit(memo, embeddings[memo.id]?.similarityTo(queryEmbedding)) }
            .sortedByDescending { it.similarity ?: Float.NEGATIVE_INFINITY }

    /**
     * [query] に関連するメモを、類似度が高い順に返す。
     *
     * 次のどちらかに当てはまるメモを「関連する」とみなす。
     * - メモのベクトルと検索語のベクトルの類似度が [MIN_SIMILARITY] 以上
     * - メモ本文に検索語がそのまま含まれている（大文字と小文字は区別しない）
     *
     * ベクトルがまだ無いメモは2つ目の条件でしか見つからず、並び順は最後になる。
     */
    fun rank(
        query: SearchQuery,
        queryEmbedding: Embedding,
        memos: List<Memo>,
        embeddings: Map<MemoId, Embedding>,
    ): List<SearchHit> =
        score(queryEmbedding, memos, embeddings).filter { hit ->
            val similarity = hit.similarity
            hit.memo.content.contains(query.value) ||
                (similarity != null && similarity >= MIN_SIMILARITY)
        }
}
