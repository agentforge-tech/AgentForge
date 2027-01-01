package cloud.changlu.agentforge.service.modules.agent.runtime.mode.react;

/** 网站 AI 最终回答的展示协议。只在创建 Agent 时追加，不修改用户保存的配置。 */
final class AnswerStylePrompt {
    private AnswerStylePrompt() {}

    private static final String RULES =
            "## 最终回答的参考引用\n"
                    + "仅在自然语言回答中，用 [[cite:type|title|url]] 标注直接依据已提供资料或工具结果的内容。"
                    + "引用紧跟对应内容，可放在句中、句末或段末。每条引用单行闭合，多来源分别标注。\n"
                    + "type 仅用英文小写：yuque（语雀文档）、knowledge（自定义知识库）、"
                    + "github（GitHub）、web（其他网页）。title 用真实标题，换行改为空格，"
                    + "竖线和连续右方括号分别换为全角｜和］］。\n"
                    + "url 原样使用来源的完整 HTTP(S) 地址或自定义知识库的 /knowledge/ 路径，"
                    + "保留 visitUrl 中的标识。不要编造来源、标题或地址，不得包含访问密钥。"
                    + "缺少真实标题或可靠地址时不生成标记。\n"
                    + "不重复列出书名和裸链接，不输出图标或 HTML。普通导航和下载保留 Markdown 链接。"
                    + "代码、JSON、工具参数及其他严格格式输出中不要添加引用。";

    static String appendSystemPrompt(String systemPrompt) {
        return systemPrompt == null || systemPrompt.isEmpty()
                ? RULES
                : systemPrompt + "\n\n" + RULES;
    }
}
