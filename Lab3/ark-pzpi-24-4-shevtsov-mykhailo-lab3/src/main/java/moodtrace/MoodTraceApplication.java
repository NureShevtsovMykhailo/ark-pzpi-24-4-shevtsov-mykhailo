package moodtrace;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class  MoodTraceApplication {
    public static void main(String[] args) {
        SpringApplication.run(MoodTraceApplication.class, args);
    }
}