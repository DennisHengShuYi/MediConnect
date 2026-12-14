package com.mediconnect.web;

import java.io.IOException;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardFilterPattern;

/** Opens index.html in Karaf when the address has nothing after the port. Spring Boot does this by itself. */
@Component(service = Filter.class)
@HttpWhiteboardFilterPattern("/*")
public class HomeRedirect extends HttpFilter {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (request.getRequestURI().equals("/")) {
            response.sendRedirect("/index.html");
        } else {
            chain.doFilter(request, response);
        }
    }
}
