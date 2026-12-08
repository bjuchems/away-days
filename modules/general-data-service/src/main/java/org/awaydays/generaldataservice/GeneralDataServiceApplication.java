package org.awaydays.generaldataservice;

import org.awaydays.generaldataservice.service.SetupService;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableFeignClients
public class GeneralDataServiceApplication {
    public static void main(String[] args) {
        try (var context = SpringApplication.run(GeneralDataServiceApplication.class, args)) {
            context.getBean(SetupService.class);
        }
    }
}
