package com.autoworld.vehiclerental;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableDiscoveryClient // MS2 s'enregistre dans Eureka (facultatif avec la dependance, mais explicite)
@EnableFeignClients
@EnableScheduling
public class VehicleRentalServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(VehicleRentalServiceApplication.class, args);
	}

}
