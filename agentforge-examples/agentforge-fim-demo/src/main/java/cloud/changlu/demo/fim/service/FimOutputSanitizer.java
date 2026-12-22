package cloud.changlu.demo.fim.service;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * 输出兜底解码器：把 tokenizer 未正确解码的产物还原成可读文本。
 *
 * <p><b>为什么需要它</b>：部分 OpenAI-compatible 部署（实测 Xinference + Transformers engine 加载的
 * CodeQwen1.5-7B）decoder 链路异常，模型生成的换行与空格没有被还原，而是原样吐出两类标记：
 *
 * <ul>
 *   <li>{@code <0x0A>}：byte-fallback 表示法，{@code 0x0A} 就是换行 {@code \n}。实测该串占 12 个 token，
 *       说明它是模型逐字符生成的<b>文本</b>而非特殊 Token，因此服务端未做任何特殊处理；
 *   <li>{@code ▁}（U+2581）：SentencePiece 的空格标记。
 * </ul>
 *
 * <p><b>两者性质不同</b>，处理方式也不同：
 *
 * <ul>
 *   <li>{@code ▁} 与 {@code <0xXX>} 出现在<b>文本内容</b>里，可由本类无损还原；
 *   <li>另有一类"字节正确、显示成 {@code â–}}}"的现象是 SSE 响应头缺少 {@code charset=UTF-8}， 浏览器按 Latin-1
 *       解码所致，<b>必须</b>在 {@code Content-Type} 上修，与本类无关。
 * </ul>
 *
 * <p><b>流式安全</b>：{@code <0x0A>} 理论上可能被切分到相邻两个 chunk（例如 {@code "<0x0"} + {@code "A>"}）。
 * 本类会把"可能是未完成标记"的尾巴暂存，等下一块到齐再输出，因此不会把半个标记渲染到编辑器里。 单字符 {@code ▁} 不存在拆半问题。
 *
 * <p><b>正确解法仍在服务端</b>：重装与模型匹配的 tokenizer（或换 vLLM engine 重载）。本类只是让前端先可用。
 *
 * @author changlu
 * @date 2026/12/22
 */
public final class FimOutputSanitizer {

    /** 完整的 byte-fallback 标记固定 6 个字符：{@code <0xNN>}。 */
    private static final int TOKEN_LENGTH = 6;

    /** SentencePiece 空格标记。 */
    private static final char SENTENCEPIECE_SPACE = '\u2581';

    /** GPT-2 / tiktoken 空格标记，一并还原以便兼容 ByteLevel 词表。 */
    private static final char GPT2_SPACE = '\u0120';

    private final StringBuilder pending = new StringBuilder();
    private final StringBuilder emitted = new StringBuilder();
    private final boolean enabled;

    public FimOutputSanitizer(boolean enabled) {
        this.enabled = enabled;
    }

    /** 一次性还原整段文本（非流式场景）。 */
    public static String sanitize(String text) {
        if (text == null) {
            return "";
        }
        FimOutputSanitizer sanitizer = new FimOutputSanitizer(true);
        return sanitizer.feed(text) + sanitizer.flush();
    }

    /**
     * 喂入一个增量块，返回当前可安全下发的文本。
     *
     * <p>尾部若是未完成的标记会先压住，返回内容可能比输入短，属正常现象。
     */
    public String feed(String delta) {
        if (delta != null && !delta.isEmpty()) {
            pending.append(delta);
        }
        return drain(false);
    }

    /**
     * 流结束时调用，把此前压住的尾巴全部吐出。
     *
     * <p>被 {@code max_tokens} 截断时，上游可能只吐出半个标记（实测出现过结尾 {@code "<0x0A"} 缺 {@code >}），此时按
     * byte-fallback 语义尽量还原，避免把标记残片显示给用户。
     */
    public String flush() {
        return drain(true);
    }

    /** 已累计下发的文本，可直接作为最终的 {@code completion}。 */
    public String completion() {
        return emitted.toString();
    }

    /** 仅供单元测试断言"被压住的尾巴"，生产代码不应依赖。 */
    String pendingForTest() {
        return pending.toString();
    }

    private String drain(boolean flushAll) {
        if (!enabled) {
            String all = pending.toString();
            pending.setLength(0);
            emitted.append(all);
            return all;
        }
        int holdFrom = flushAll ? pending.length() : partialTokenStart(pending);
        String ready = pending.substring(0, holdFrom);
        pending.delete(0, holdFrom);
        String decoded = decode(flushAll ? repairTruncatedToken(ready) : ready);
        emitted.append(decoded);
        return decoded;
    }

    /** 找出尾部"可能还没收全"的标记起始位置；没有则返回长度（全部可发）。 */
    private static int partialTokenStart(CharSequence text) {
        int maxBack = Math.min(TOKEN_LENGTH - 1, text.length());
        for (int back = 1; back <= maxBack; back++) {
            int start = text.length() - back;
            if (text.charAt(start) != '<') {
                continue;
            }
            if (isIncompletePrefix(text.subSequence(start, text.length()))) {
                return start;
            }
        }
        return text.length();
    }

    private static boolean isIncompletePrefix(CharSequence candidate) {
        int length = candidate.length();
        if (length < 1 || length >= TOKEN_LENGTH || candidate.charAt(0) != '<') {
            return false;
        }
        if (length == 1) {
            return true;
        }
        if (candidate.charAt(1) != '0') {
            return false;
        }
        if (length == 2) {
            return true;
        }
        char third = candidate.charAt(2);
        if (third != 'x' && third != 'X') {
            return false;
        }
        for (int i = 3; i < length; i++) {
            if (Character.digit(candidate.charAt(i), 16) < 0) {
                return false;
            }
        }
        return true;
    }

    private static String decode(String text) {
        if (text.isEmpty()) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            if (isTokenAt(text, index)) {
                // 连续标记要作为整体按 UTF-8 解码，否则中文（3 字节一个字符）会被拆成乱码。
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                while (isTokenAt(text, index)) {
                    bytes.write(byteValue(text, index));
                    index += TOKEN_LENGTH;
                }
                out.append(decodeBytes(bytes.toByteArray()));
                continue;
            }
            char current = text.charAt(index);
            out.append(current == SENTENCEPIECE_SPACE || current == GPT2_SPACE ? ' ' : current);
            index++;
        }
        return out.toString();
    }

    private static boolean isTokenAt(String text, int index) {
        if (index + TOKEN_LENGTH > text.length()) {
            return false;
        }
        if (text.charAt(index) != '<' || text.charAt(index + 1) != '0') {
            return false;
        }
        char third = text.charAt(index + 2);
        if (third != 'x' && third != 'X') {
            return false;
        }
        return Character.digit(text.charAt(index + 3), 16) >= 0
                && Character.digit(text.charAt(index + 4), 16) >= 0
                && text.charAt(index + 5) == '>';
    }

    private static int byteValue(String text, int index) {
        return Character.digit(text.charAt(index + 3), 16) * 16
                + Character.digit(text.charAt(index + 4), 16);
    }

    /**
     * 修补结尾被截断的标记。
     *
     * <p>例如 {@code "a<0x0A"}（缺 {@code >}）或 {@code "a<0x"}：能确定字节值就还原成字符， 否则原样保留 —— 残缺但可读，总好过丢掉整段补全。
     */
    private static String repairTruncatedToken(String text) {
        int marker = text.lastIndexOf('<');
        if (marker < 0) {
            return text;
        }
        String tail = text.substring(marker);
        if (tail.length() >= TOKEN_LENGTH || !tail.startsWith("<0")) {
            return text;
        }
        // 从残缺片段里尽量解析已写全的两位十六进制
        int value = -1;
        if (tail.length() >= 5) {
            char high = tail.charAt(3);
            char low = tail.charAt(4);
            if (Character.digit(high, 16) >= 0 && Character.digit(low, 16) >= 0) {
                value = Character.digit(high, 16) * 16 + Character.digit(low, 16);
            }
        }
        String prefix = text.substring(0, marker);
        if (value < 0) {
            return text;
        }
        return prefix + decodeBytes(new byte[] {(byte) value});
    }

    private static String decodeBytes(byte[] bytes) {
        CharsetDecoder decoder =
                StandardCharsets.UTF_8
                        .newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            return decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ignored) {
            // 单字节兜底：不能因个别坏字节把整段补全丢掉。
            return new String(bytes, StandardCharsets.ISO_8859_1);
        }
    }
}
