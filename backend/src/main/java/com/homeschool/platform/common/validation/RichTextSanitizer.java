package com.homeschool.platform.common.validation;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Whitelist;

public final class RichTextSanitizer {

    private static final Whitelist WHITELIST = Whitelist.relaxed()
            .addTags("p", "div", "br", "h1", "h2", "h3", "ul", "ol", "li",
                    "strong", "em", "u", "blockquote", "a", "img",
                    "table", "thead", "tbody", "tr", "th", "td")
            .addAttributes("a", "target", "rel")
            .preserveRelativeLinks(true);

    private RichTextSanitizer() {
    }

    public static String clean(String content) {
        Document.OutputSettings outputSettings =
                new Document.OutputSettings().prettyPrint(false);
        return Jsoup.clean(
                content == null ? "" : content.trim(),
                "",
                WHITELIST,
                outputSettings);
    }
}
