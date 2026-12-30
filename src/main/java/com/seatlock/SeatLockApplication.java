package com.seatlock;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SeatLockApplication {

    public static void main(String[] args) {
        // Also avoids Postgres rejecting legacy zone IDs such as "Asia/Calcutta".
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(SeatLockApplication.class, args);
    }
}
