package com.fleetpulse.coreapi.adapters.in.docs;

import java.net.URI;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Swagger page of the API contract, public (FTW-220, moved from the Spring gateway in FTW-319). */
@RestController
class DocsController {

    @GetMapping("/api/docs")
    ResponseEntity<Void> redirect() {
        // The full name: "/api/docs/{proxy+}" of Amazon API Gateway may not match an empty name.
        return ResponseEntity.status(308).location(URI.create("/api/docs/index.html"))
            .cacheControl(CacheControl.noCache()).build();
    }

    @GetMapping("/api/docs/{*file}")
    ResponseEntity<Resource> resource(@PathVariable String file) {
        String name = file.equals("/") ? "/index.html" : file;
        MediaType type = switch (name) {
            case "/index.html" -> MediaType.TEXT_HTML;
            case "/init.js", "/swagger-ui-bundle.js" -> MediaType.valueOf("text/javascript");
            case "/swagger-ui.css" -> MediaType.valueOf("text/css");
            case String path when path.matches("/(openapi|components|paths/[a-z]+)[.]yaml") ->
                MediaType.valueOf("application/yaml");
            default -> null;
        };
        if (type == null) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = new ClassPathResource("docs" + name);
        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(type).body(resource);
    }
}
