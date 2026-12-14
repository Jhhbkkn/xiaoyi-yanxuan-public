package com.xiaoyi.yanxuan.assistant;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {
    private boolean enabled;
    private String apiKey = "";
    private String baseUrl = "https://api.deepseek.com";
    private String model = "deepseek-flash";
    private int maxOutputTokens = 1200;
    private int timeoutSeconds = 60;
    private int userDailyLimit = 30;
    private int dailyLimit = 60;
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean value) { enabled = value; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String value) { apiKey = value; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String value) { baseUrl = value; }
    public String getModel() { return model; }
    public void setModel(String value) { model = value; }
    public int getMaxOutputTokens() { return Math.max(128, Math.min(2400, maxOutputTokens)); }
    public void setMaxOutputTokens(int value) { maxOutputTokens = value; }
    public int getTimeoutSeconds() { return Math.max(5, Math.min(75, timeoutSeconds)); }
    public void setTimeoutSeconds(int value) { timeoutSeconds = value; }
    public int getUserDailyLimit() { return Math.max(1, Math.min(1000, userDailyLimit)); }
    public void setUserDailyLimit(int value) { userDailyLimit = value; }
    public int getDailyLimit() { return Math.max(1, Math.min(10000, dailyLimit)); }
    public void setDailyLimit(int value) { dailyLimit = value; }
    public boolean ready() { return enabled && apiKey != null && !apiKey.isBlank(); }
}
