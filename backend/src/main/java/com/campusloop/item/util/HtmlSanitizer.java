package com.campusloop.item.util;

import java.util.regex.Pattern;

/**
 * 富文本最小安全清洗：移除 script/style 块、事件属性、javascript 伪协议与 on* 脚本。
 * 注意：本类为课程 MVP 级清洗；正式环境应使用专门的 HTML 消毒库。
 */
public final class HtmlSanitizer {

    private static final Pattern SCRIPT_BLOCK = Pattern.compile("(?is)<script[\\s\\S]*?</script>");
    private static final Pattern STYLE_BLOCK = Pattern.compile("(?is)<style[\\s\\S]*?</style>");
    private static final Pattern ON_EVENT_ATTR = Pattern.compile("(?is)\\son\\w+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^>\\s]+)");
    private static final Pattern JAVASCRIPT_URL = Pattern.compile("(?i)javascript\\s*:");

    private HtmlSanitizer() {
    }

    public static String sanitize(String html) {
        if (html == null) {
            return "";
        }
        String cleaned = html;
        cleaned = SCRIPT_BLOCK.matcher(cleaned).replaceAll("");
        cleaned = STYLE_BLOCK.matcher(cleaned).replaceAll("");
        cleaned = ON_EVENT_ATTR.matcher(cleaned).replaceAll("");
        cleaned = JAVASCRIPT_URL.matcher(cleaned).replaceAll("");
        return cleaned;
    }
}
