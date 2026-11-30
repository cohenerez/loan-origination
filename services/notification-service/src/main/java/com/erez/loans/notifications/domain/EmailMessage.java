package com.erez.loans.notifications.domain;

import org.springframework.web.util.HtmlUtils;


public record EmailMessage(String subject, String body, Language language) {

    public EmailMessage(String subject, String body) {
        this(subject, body, Language.ENGLISH);
    }

    public String html() {
        StringBuilder html = new StringBuilder()
                .append("<!DOCTYPE html><html lang=\"").append(language.code())
                .append("\" dir=\"").append(language.direction()).append("\">")
                .append("<head><meta charset=\"UTF-8\"></head>")
                .append("<body dir=\"").append(language.direction()).append("\" style=\"")
                .append("font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;")
                .append("text-align:").append(language == Language.HEBREW ? "right" : "left").append("\">");
        for (String paragraph : body.strip().split("\n\n")) {
            html.append("<p>").append(HtmlUtils.htmlEscape(paragraph, "UTF-8").replace("\n", "<br>")).append("</p>");
        }
        return html.append("</body></html>").toString();
    }
}
