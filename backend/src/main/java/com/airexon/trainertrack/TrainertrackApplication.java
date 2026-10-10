package com.airexon.trainertrack;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TrainertrackApplication {

	public static void main(String[] args) {
		SpringApplication.run(TrainertrackApplication.class, args);
	}

}
