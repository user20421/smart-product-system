package com.smart.system.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "admin.bootstrap", name = "enabled", havingValue = "true")
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapService bootstrapService;
    private final String username;
    private final String password;

    public AdminBootstrapRunner(
            AdminBootstrapService bootstrapService,
            @Value("${admin.bootstrap.username:admin}") String username,
            @Value("${admin.bootstrap.password:}") String password
    ) {
        this.bootstrapService = bootstrapService;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (bootstrapService.bootstrap(username, password)) {
            log.info("Initial administrator created");
        } else {
            log.info("Administrator bootstrap skipped because system users already exist");
        }
    }
}
