package com.example.GymProject;

import org.springframework.boot.SpringApplication;

public class TestGymProjectApplication {

	public static void main(String[] args) {
		SpringApplication.from(GymProjectApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
