#!/usr/bin/env bash
#
# 真实测试验证：Xinference Chat Completions + 思考开关 + function calling（非流式 & 流式）
#
# 用法：
#   bash verify-xinference-chat.sh
#
# 可选环境变量：
#   XINFERENCE_BASE_URL  默认 http://127.0.0.1:9997/v1
#   XINFERENCE_MODEL     默认 Qwen3-xB-A3B（按实际启动模型修改）
#   XINFERENCE_API_KEY   默认空（未开启鉴权的本地部署）
#
set -euo pipefail

BASE="${XINFERENCE_BASE_URL:-http://127.0.0.1:9997/v1}"
MODEL="${XINFERENCE_MODEL:-Qwen3-xB-A3B}"
API_KEY="${XINFERENCE_API_KEY:-}"

AUTH_ARGS=()
if [ -n "$API_KEY" ]; then
  AUTH_ARGS=(-H "Authorization: Bearer $API_KEY")
fi

TOOLS='[{"type":"function","function":{"name":"get_weather","description":"查询指定城市的当前天气","parameters":{"type":"object","properties":{"city":{"type":"string","description":"城市名"}},"required":["city"]}}}]'
USER='[{"role":"user","content":"杭州今天天气怎么样？"}]'

echo "=================================================================="
echo "① 非流式（关闭思考）：请求模型调用 get_weather 工具"
echo "   观察 reasoning_effort=off + chat_template_kwargs.enable_thinking=false"
echo "=================================================================="
RESP=$(curl -sS "$BASE/chat/completions" \
  -H 'Content-Type: application/json' \
  "${AUTH_ARGS[@]}" \
  -d "{\"model\":\"$MODEL\",\"messages\":$USER,\"tools\":$TOOLS,\"tool_choice\":\"auto\",\"reasoning_effort\":\"off\",\"chat_template_kwargs\":{\"enable_thinking\":false}}")
echo "$RESP"

echo
echo "=================================================================="
echo "② 解析 tool_calls / finish_reason / 思考字段（需要 jq）"
echo "=================================================================="
if command -v jq >/dev/null 2>&1; then
  echo "$RESP" | jq '.choices[0].message.tool_calls'
  echo "finish_reason      = $(echo "$RESP" | jq -r '.choices[0].finish_reason')"
  echo "content            = $(echo "$RESP" | jq -r '.choices[0].message.content')"
  echo "reasoning_content  = $(echo "$RESP" | jq -r '.choices[0].message.reasoning_content // "(none)"')"
  echo "cached_tokens      = $(echo "$RESP" | jq -r '.usage.prompt_tokens_details.cached_tokens // 0')"
else
  echo "（未安装 jq，跳过解析）"
fi

echo
echo "=================================================================="
echo "③ 流式：观察 data: 增量帧与 usage 尾帧（choices=[]）"
echo "=================================================================="
curl -sN "$BASE/chat/completions" \
  -H 'Content-Type: application/json' \
  "${AUTH_ARGS[@]}" \
  -d "{\"model\":\"$MODEL\",\"stream\":true,\"stream_options\":{\"include_usage\":true},\"messages\":$USER,\"tools\":$TOOLS,\"tool_choice\":\"auto\",\"reasoning_effort\":\"off\",\"chat_template_kwargs\":{\"enable_thinking\":false}}"

echo
echo "完成。"
