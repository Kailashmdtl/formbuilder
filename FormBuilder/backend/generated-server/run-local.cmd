@echo off
rem Starts the FormBuilder backend on http://localhost:8080 without Docker or SQL Server:
rem profile "local" = H2 file database in .\data, no Docker Compose; "-P!webapp" skips JHipster's unused admin UI.
rem The FormBuilder UI: run "npm start" in ..\..\frontend (http://localhost:4200) or "npm run build:backend" to serve it on 8080.
call "%~dp0mvnw.cmd" -P!webapp -Dspring-boot.run.profiles=secret-samples,local spring-boot:run %*
