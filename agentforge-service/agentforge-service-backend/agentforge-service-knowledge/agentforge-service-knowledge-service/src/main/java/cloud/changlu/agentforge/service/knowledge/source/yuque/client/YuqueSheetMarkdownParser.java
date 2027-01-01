package cloud.changlu.agentforge.service.knowledge.source.yuque.client;

/**
 * 语雀 Sheet 文档转 Markdown（简化版）。
 *
 * <p>语雀 sheet 原始数据为 deflate 压缩的 JSON，此处负责解压并按行列渲染为 Markdown 表格。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class YuqueSheetMarkdownParser {

    private YuqueSheetMarkdownParser() {}

    /** 解析语雀 sheet 内容，转换为 Markdown 格式。 */
    public static String parse(String rawContent) {
        if (rawContent == null || rawContent.trim().isEmpty()) {
            return "";
        }
        try {
            com.google.gson.JsonObject content =
                    new com.google.gson.Gson()
                            .fromJson(rawContent, com.google.gson.JsonObject.class);
            if (content == null || !content.has("sheet") || content.get("sheet").isJsonNull()) {
                return "";
            }
            String sheetStr = content.get("sheet").getAsString();
            if (sheetStr == null || sheetStr.trim().isEmpty()) {
                return "";
            }
            String inflated = inflateSheet(sheetStr);
            com.google.gson.JsonArray sheetList =
                    new com.google.gson.Gson().fromJson(inflated, com.google.gson.JsonArray.class);
            StringBuilder markdown = new StringBuilder();
            if (sheetList != null) {
                for (com.google.gson.JsonElement element : sheetList) {
                    if (markdown.length() > 0) {
                        markdown.append("\n\n");
                    }
                    markdown.append(genMarkdownTable(element.getAsJsonObject()));
                }
            }
            return markdown.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String inflateSheet(String sheetStr) {
        byte[] input = sheetStr.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        java.util.zip.Inflater inflater = new java.util.zip.Inflater();
        inflater.setInput(input);
        try (java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0) {
                    if (inflater.needsInput()) {
                        break;
                    }
                    if (inflater.needsDictionary()) {
                        return "";
                    }
                } else {
                    output.write(buffer, 0, count);
                }
            }
            return output.toString(java.nio.charset.StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return "";
        } finally {
            inflater.end();
        }
    }

    private static String genMarkdownTable(com.google.gson.JsonObject sheet) {
        if (sheet == null) {
            return "";
        }
        String sheetName =
                sheet.has("name") && !sheet.get("name").isJsonNull()
                        ? sheet.get("name").getAsString()
                        : null;
        StringBuilder result = new StringBuilder();
        if (sheetName != null && !sheetName.trim().isEmpty()) {
            result.append("## ").append(sheetName).append("\n\n");
        }
        if (!sheet.has("data") || sheet.get("data").isJsonNull()) {
            return result.toString();
        }
        com.google.gson.JsonObject data = sheet.getAsJsonObject("data");
        java.util.List<Integer> rowIndexes = new java.util.ArrayList<Integer>();
        int colMax = -1;
        for (String rowKey : data.keySet()) {
            rowIndexes.add(Integer.parseInt(rowKey));
            com.google.gson.JsonObject rowData = data.getAsJsonObject(rowKey);
            for (String colKey : rowData.keySet()) {
                int col = Integer.parseInt(colKey);
                if (col > colMax) {
                    colMax = col;
                }
            }
        }
        java.util.Collections.sort(rowIndexes);
        if (colMax < 0) {
            return result.toString();
        }
        int colCount = colMax + 1;
        StringBuilder table = new StringBuilder();
        table.append("|");
        for (int col = 0; col < colCount; col++) {
            table.append(" ").append(columnName(col)).append(" |");
        }
        table.append("\n|");
        for (int col = 0; col < colCount; col++) {
            table.append(" --- |");
        }
        for (Integer rowIdx : rowIndexes) {
            com.google.gson.JsonObject rowData = data.getAsJsonObject(String.valueOf(rowIdx));
            table.append("\n|");
            for (int col = 0; col < colCount; col++) {
                String content = "";
                if (rowData != null && rowData.has(String.valueOf(col))) {
                    com.google.gson.JsonObject cell = rowData.getAsJsonObject(String.valueOf(col));
                    if (cell != null && cell.has("v") && !cell.get("v").isJsonNull()) {
                        content = cell.get("v").getAsString();
                    }
                }
                content = content == null ? "" : content.replace("\n", "<br>").replace("|", "\\|");
                table.append(" ").append(content).append(" |");
            }
        }
        return result.append(table).toString();
    }

    private static String columnName(int index) {
        StringBuilder result = new StringBuilder();
        int current = index;
        do {
            result.insert(0, (char) ('A' + (current % 26)));
            current = current / 26 - 1;
        } while (current >= 0);
        return result.toString();
    }
}
