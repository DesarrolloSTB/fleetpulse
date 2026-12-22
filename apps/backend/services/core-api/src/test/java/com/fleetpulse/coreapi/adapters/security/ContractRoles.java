package com.fleetpulse.coreapi.adapters.security;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.config.YamlMapFactoryBean;
import org.springframework.core.io.FileSystemResource;

record ContractRoles(Map<String, List<?>> operations) {
    static ContractRoles read() throws IOException {
        Map<String, List<?>> operations = new HashMap<>();
        try (var paths = Files.list(Path.of(System.getProperty("fleetpulse.contract-paths")))) {
            for (Path path : paths.filter(file -> file.toString().endsWith(".yaml")).toList()) {
                var yaml = new YamlMapFactoryBean();
                yaml.setResources(new FileSystemResource(path));
                for (Object item : yaml.getObject().values()) {
                    for (Object value : ((Map<?, ?>) item).values()) {
                        if (value instanceof Map<?, ?> operation && operation.get("operationId") instanceof String id
                                && operation.get("x-roles") instanceof List<?> roles) {
                            operations.put(id, roles);
                        }
                    }
                }
            }
        }
        return new ContractRoles(operations);
    }
}
