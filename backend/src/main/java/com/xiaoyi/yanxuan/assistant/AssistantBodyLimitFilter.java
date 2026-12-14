package com.xiaoyi.yanxuan.assistant;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** JSON bodies are not covered by Tomcat's form-post size setting. */
@Component
public class AssistantBodyLimitFilter extends OncePerRequestFilter {
    private static final int ASSISTANT_MAX_BYTES = 96 * 1024;
    private static final int IMPORT_MAX_BYTES = 512 * 1024;

    private static int limitFor(HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) {
            return -1;
        }
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        if ("/api/assistant/chat".equals(path)
                || "/api/universities/source-records/selection-assessment".equals(path)) {
            return ASSISTANT_MAX_BYTES;
        }
        if ("/api/workspace/import".equals(path)
                || "/api/workspace/import/precheck".equals(path)) {
            return IMPORT_MAX_BYTES;
        }
        return -1;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return limitFor(request) < 0;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        int maxBytes = limitFor(request);
        byte[] bytes = request.getInputStream().readNBytes(maxBytes + 1);
        if (bytes.length > maxBytes) {
            response.setStatus(413); response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"success\":false,\"message\":\"请求内容过长，请减少条目或上下文后重试。\"}"); return;
        }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override public ServletInputStream getInputStream() {
                var input = new ByteArrayInputStream(bytes);
                return new ServletInputStream() {
                    public int read() { return input.read(); }
                    public int read(byte[] b, int off, int len) { return input.read(b,off,len); }
                    public boolean isFinished() { return input.available() == 0; }
                    public boolean isReady() { return true; }
                    public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException(); }
                };
            }
            @Override public BufferedReader getReader() { return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8)); }
        },response);
    }
}
