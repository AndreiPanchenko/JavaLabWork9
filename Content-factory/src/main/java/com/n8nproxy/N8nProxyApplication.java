package com.n8nproxy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class N8nProxyApplication {
    public static void main(String[] args) {
        SpringApplication.run(N8nProxyApplication.class, args);
        System.out.println("http://localhost:8080");
    }
}