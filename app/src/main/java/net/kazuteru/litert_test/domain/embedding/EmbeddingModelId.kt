package net.kazuteru.litert_test.domain.embedding

/**
 * どのモデル（と、その使い方）で計算したベクトルかを表すID（値オブジェクト）。
 * IDが違うベクトル同士は、別の「意味の地図」の上の座標なので比べられない。
 */
@JvmInline
value class EmbeddingModelId(val value: String)
