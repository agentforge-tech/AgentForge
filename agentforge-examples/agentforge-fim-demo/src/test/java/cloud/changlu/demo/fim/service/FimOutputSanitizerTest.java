package cloud.changlu.demo.fim.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FimOutputSanitizer} 单元测试。
 *
 * @author changlu
 * @date 2026/12/22
 */
public class FimOutputSanitizerTest {

    @Test
    void shouldRestoreNewlineFromByteFallback() {
        assertEquals("a\nb", FimOutputSanitizer.sanitize("a<0x0A>b"));
    }

    @Test
    void shouldRestoreSentencePieceSpace() {
        assertEquals(
                " return a + b", FimOutputSanitizer.sanitize("\u2581return\u2581a\u2581+\u2581b"));
    }

    @Test
    void shouldRestoreGpt2Space() {
        assertEquals("hello world", FimOutputSanitizer.sanitize("hello\u0120world"));
    }

    @Test
    void shouldHandleRealBrokenOutput() {
        String broken = "\u2581return a + b \n\n print(add(2,3))<0x0A>Giospy";
        String expected = " return a + b \n\n print(add(2,3))\nGiospy";
        assertEquals(expected, FimOutputSanitizer.sanitize(broken));
    }

    @Test
    void shouldDecodeConsecutiveBytesAsUtf8() {
        // 中文「中」的 UTF-8 是 E4 B8 AD，连续三个字节标记必须整体解码。
        assertEquals("中", FimOutputSanitizer.sanitize("<0xE4><0xB8><0xAD>"));
    }

    @Test
    void shouldKeepPlainTextUntouched() {
        String text = "def add(a, b):\n    return a + b";
        assertEquals(text, FimOutputSanitizer.sanitize(text));
    }

    @Test
    void shouldHoldIncompleteTokenAcrossChunks() {
        FimOutputSanitizer sanitizer = new FimOutputSanitizer(true);

        // "<0x0" 是半个标记，必须压住不下发
        assertEquals("a", sanitizer.feed("a<0x0"));
        assertTrue(sanitizer.pendingForTest().startsWith("<0x0"));

        // 补齐后一次吐出换行
        assertEquals("\nb", sanitizer.feed("A>b"));
        assertEquals("a\nb", sanitizer.completion());
    }

    @Test
    void shouldNotHoldOrdinaryLessThan() {
        FimOutputSanitizer sanitizer = new FimOutputSanitizer(true);
        // "<" 后面不是 0x 的合法前缀，应立即下发
        assertEquals("a < b", sanitizer.feed("a < b"));
    }

    @Test
    void shouldFlushPendingTailOnEnd() {
        FimOutputSanitizer sanitizer = new FimOutputSanitizer(true);
        sanitizer.feed("tail<0x0");
        assertEquals("<0x0", sanitizer.flush());
        assertEquals("tail<0x0", sanitizer.completion());
    }

    @Test
    void shouldRepairTruncatedTokenAtEnd() {
        // 被 max_tokens 截断：结尾 "<0x0A" 缺 ">"，但字节值已完整，应还原成换行
        assertEquals("abc\n", FimOutputSanitizer.sanitize("abc<0x0A"));
    }

    @Test
    void shouldKeepUnparsableTailAsIs() {
        // 只剩 "<0x0"，无法确定字节值，原样保留（残缺但可读，不丢整段补全）
        assertEquals("abc<0x0", FimOutputSanitizer.sanitize("abc<0x0"));
    }

    @Test
    void shouldPassThroughWhenDisabled() {
        FimOutputSanitizer sanitizer = new FimOutputSanitizer(false);
        assertEquals("a<0x0A>b", sanitizer.feed("a<0x0A>b"));
    }

    @Test
    void shouldNotProduceMojibakeForChineseText() {
        String result = FimOutputSanitizer.sanitize("<0xE4><0xB8><0xAD>abc");
        assertFalse(result.contains("â"));
        assertTrue(result.startsWith("中"));
    }
}
