package net.kazuteru.litert_test.infrastructure.litertlm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [LitertLmFile] の、モデルファイルの判定とファイル名の整え方のテスト。 */
class LitertLmFileTest {

    @Test
    fun hasMagic_recognisesBundle() {
        assertTrue(LitertLmFile.hasMagic("LITERTLM".toByteArray()))
    }

    @Test
    fun hasMagic_rejectsOtherFiles() {
        assertFalse(LitertLmFile.hasMagic("GGUF\u0003\u0000\u0000\u0000".toByteArray()))
        assertFalse(LitertLmFile.hasMagic(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)))
        assertFalse(LitertLmFile.hasMagic(byteArrayOf(0xd0.toByte(), 0x13, 0x5e, 0xc4.toByte())))
    }

    @Test
    fun hasMagic_rejectsFileShorterThanMagic() {
        assertFalse(LitertLmFile.hasMagic("LITERTLM".toByteArray(), length = 4))
        assertFalse(LitertLmFile.hasMagic(ByteArray(0)))
    }

    @Test
    fun fileNameFor_addsMissingExtension() {
        assertEquals("gemma.bin.litertlm", LitertLmFile.fileNameFor("gemma.bin"))
    }

    @Test
    fun fileNameFor_keepsExtensionInAnyCase() {
        assertEquals("Gemma.LITERTLM", LitertLmFile.fileNameFor("Gemma.LITERTLM"))
    }
}
