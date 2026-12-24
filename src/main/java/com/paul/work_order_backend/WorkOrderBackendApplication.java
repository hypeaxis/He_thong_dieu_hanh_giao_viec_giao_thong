package com.paul.work_order_backend;

import com.paul.work_order_backend.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class WorkOrderBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(WorkOrderBackendApplication.class, args);
	}

}
