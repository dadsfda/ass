package com.example.assistant.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class DateTimeTools {

    @Tool(description = "获取当前时间")
    public String currentDateTime() {
        return LocalDateTime.now().toString();
    }
}
