package net.kazuteru.litert_test.application.model

import net.kazuteru.litert_test.domain.embedding.EmbeddingModelId

/**
 * 読み込んだモデルの種類。種類によって、検索のしかたが変わる。
 * - 埋め込みモデル: メモと検索語をベクトルにして、類似度で探す（意味検索）
 * - LLM: メモの一覧を読ませて、関連するものを答えさせる（LLM検索）
 */
sealed interface LoadedModel {

    /** 埋め込みモデル（EmbeddingGemma など）。[id] は、このモデルで計算したベクトルに付くID。 */
    data class Embedding(val id: EmbeddingModelId) : LoadedModel

    /** 通常のLLM（Gemma3 など）。 */
    data object Llm : LoadedModel
}
