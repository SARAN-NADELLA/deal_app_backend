package com.deals_app.demo.offers;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
class LocalMerchantCors extends OncePerRequestFilter {
    @Value("${merchant.origin:https://hyperlocal-deals-merchant-v2.upliftingpine17.chatgpt.site}") String website;
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws IOException,ServletException {
        String path=request.getRequestURI();
        if ("OPTIONS".equals(request.getMethod()) && website.equals(request.getHeader("Origin"))
            && "true".equals(request.getHeader("Access-Control-Request-Private-Network"))
            && (path.equals("/products") || path.startsWith("/merchant/"))) {
            response.setHeader("Access-Control-Allow-Private-Network","true");
            response.addHeader("Vary","Access-Control-Request-Private-Network");
        }
        chain.doFilter(request,response);
    }
}
