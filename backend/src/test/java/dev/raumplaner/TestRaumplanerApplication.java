package dev.raumplaner;

import org.springframework.boot.SpringApplication;

public class TestRaumplanerApplication {

    public static void main(String[] args) {
        SpringApplication.from(RaumplanerApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
