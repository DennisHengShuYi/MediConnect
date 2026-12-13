package com.mediconnect.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Opens every page in mediconnect-web, and everything the pages refer to. New pages are checked too, so there
 * is nothing to add here for your module. Needs the MySQL from docker-compose.yml.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ContextConfiguration(initializers = TestDatabase.class)
class WebPagesIT {

    private static final String PAGES = "META-INF/resources/";

    /** Addresses in HTML, such as href="/home.html", and in scripts, such as '/shared/app.js'. */
    private static final Pattern REFERENCE =
            Pattern.compile("(?:(?:src|href)=\"|')(/[\\w/-]+\\.(?:html|js|css|svg))(?=[\"'])");

    @Autowired
    private MockMvc web;

    /** The folder webjars belongs to Swagger. */
    private static List<String> everyPage() throws IOException {
        List<String> pages = new ArrayList<>();
        for (Resource page : new PathMatchingResourcePatternResolver()
                .getResources("classpath*:" + PAGES + "**/*.html")) {
            String address = page.getURL().toString();
            address = address.substring(address.lastIndexOf(PAGES) + PAGES.length() - 1);
            if (!address.startsWith("/webjars/")) {
                pages.add(address);
            }
        }
        return pages;
    }

    private String open(String address) throws Exception {
        MockHttpServletResponse answer = web.perform(get(address)).andReturn().getResponse();
        assertEquals(200, answer.getStatus(), address);
        return new String(answer.getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    @Test
    void everyPageAndEverythingItRefersToOpens() throws Exception {
        Deque<String> toOpen = new ArrayDeque<>(everyPage());
        assertFalse(toOpen.isEmpty());
        Set<String> opened = new TreeSet<>();
        while (!toOpen.isEmpty()) {
            String address = toOpen.pop();
            if (opened.add(address)) {
                Matcher reference = REFERENCE.matcher(open(address));
                while (reference.find()) {
                    toOpen.add(reference.group(1));
                }
            }
        }
        assertTrue(opened.containsAll(Set.of("/shared/style.css", "/shared/app.js", "/shared/menu.js")),
                opened.toString());
    }

    @Test
    void everyPageHasWhatThisProjectExpects() throws Exception {
        for (String page : everyPage()) {
            String html = open(page);
            assertTrue(html.contains("<meta charset=\"utf-8\">"), page);
            assertTrue(html.contains("name=\"viewport\""), page + " needs this to fit on a phone");
            assertTrue(html.contains("<title>"), page);
            assertTrue(html.contains("/shared/style.css"), page);
            assertTrue(html.contains("Content-Security-Policy"), page + " needs this to block scripts in names");
        }
    }

    @Test
    void theHomeAddressOpensMediConnect() throws Exception {
        web.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
    }
}
