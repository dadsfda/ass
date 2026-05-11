package com.example.assistant.tools;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class WebFetchTools {

    @Tool(description = "抓取网页标题")
    public String fetchTitle(String url) throws Exception {
        Document document = Jsoup.connect(url).get();
        return document.title();
    }
}
