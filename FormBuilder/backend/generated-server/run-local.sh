#!/bin/sh
# Starts the FormBuilder backend on http://localhost:8080 without Docker or SQL Server (H2 database in ./data).
cd "$(dirname "$0")" && ./mvnw '-P!webapp' '-Dspring-boot.run.profiles=secret-samples,local' spring-boot:run "$@"
