package com.shanchibank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ShanchiBankApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShanchiBankApplication.class, args);
    }
}
