package net.kazuteru.litert_test.domain.embedding

/**
 * IDが [modelId] のモデルで計算した値 [value]。
 * ベクトルは同じモデルで計算したもの同士でしか比べられない。また、2回の計算の間にモデルが
 * 入れ替わることもあるので、どのモデルで計算したかを値と一緒に持たせている。
 */
data class Embedded<T>(val modelId: EmbeddingModelId, val value: T)
