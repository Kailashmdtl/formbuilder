package com.formbuilder.service.generator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Adjusts the JHipster output for the generated application's run-time setup. */
final class BackendPostProcessor {

    private BackendPostProcessor() {}

    static void apply(Path backend, Consumer<String> log) throws IOException {
        Path dev = backend.resolve("src/main/resources/config/application-dev.yml");
        if (Files.exists(dev)) {
            String s = Files.readString(dev);
            // real data only: no Faker sample rows in the generated tables
            s = s.replace("contexts: dev, faker", "contexts: dev");
            // the generated Angular client runs on port 4200 (it also proxies /api, so CORS is a fallback)
            s = s.replaceFirst("allowed-origins: '", "allowed-origins: 'http://localhost:4200,");
            Files.writeString(dev, s);
            log.accept("application-dev.yml: disabled Faker sample data, allowed CORS origin http://localhost:4200.");
        }
        Path prod = backend.resolve("src/main/resources/config/application-prod.yml");
        if (Files.exists(prod)) {
            String s = Files.readString(prod);
            s = s.replaceFirst(
                "(?m)^([ ]+)url: (jdbc:sqlserver:[^\\n]+)$",
                "$1url: \\${DB_URL:$2}\n$1username: \\${DB_USERNAME:sa}\n$1password: \\${DB_PASSWORD:}"
            );
            Files.writeString(prod, s);
            log.accept("application-prod.yml: SQL Server connection reads DB_URL, DB_USERNAME and DB_PASSWORD.");
        }
    }
}
