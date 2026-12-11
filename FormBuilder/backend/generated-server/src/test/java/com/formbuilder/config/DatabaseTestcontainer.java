package com.formbuilder.config;

import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.mssqlserver.MSSQLServerContainer;

@TestConfiguration(proxyBeanMethods = false)
public class DatabaseTestcontainer {

    private static final MSSQLServerContainer DATABASE_CONTAINER = new MSSQLServerContainer(
        "mcr.microsoft.com/mssql/server:2019-CU32-GDR13-ubuntu-20.04"
    )
        // You are required to accept EULA license for SQL server containers
        // Refer to https://java.testcontainers.org/modules/databases/mssqlserver/
        //.acceptLicense()
        .withLogConsumer(new Slf4jLogConsumer(LoggerFactory.getLogger(DatabaseTestcontainer.class)))
        .withReuse(true);

    @Bean
    @ServiceConnection
    MSSQLServerContainer databaseContainer() {
        return DATABASE_CONTAINER;
    }
}
