package com.n8nproxy.util;

import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.text.TextContentRenderer;

/**
 * Утилита для очистки текста от Markdown-разметки
 */
public class MarkdownCleaner {

    /**
     * Преобразует Markdown в чистый текст
     * @param markdown текст с разметкой
     * @return чистый текст без ###, **, ` и других символов
     */
    public static String toPlainText(String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return markdown;
        }

        try {
            // Парсим Markdown
            Parser parser = Parser.builder().build();
            Node document = parser.parse(markdown);

            // Рендерим как чистый текст
            TextContentRenderer renderer = TextContentRenderer.builder().build();
            return renderer.render(document).trim();

        } catch (Exception e) {
            // Если ошибка парсинга — возвращаем как есть
            return markdown;
        }
    }
}