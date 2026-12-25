package com.syfe.finance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point for the personal finance backend. */
@SpringBootApplication
public class FinanceApplication {

    /**
     * Starts the embedded HTTP server and application context.
     *
     * @param args Spring Boot command-line arguments
     */
    public static void main(String[] args) {
        SpringApplication.run(FinanceApplication.class, args);
    }
}
