package com.mediconnect.web;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.http.whiteboard.propertytypes.HttpWhiteboardResource;

/** Shows the pages in Karaf. Spring Boot finds META-INF/resources by itself, so it does not use this class. */
@Component(service = WebPages.class)
@HttpWhiteboardResource(pattern = "/*", prefix = "/META-INF/resources")
public class WebPages {
}
