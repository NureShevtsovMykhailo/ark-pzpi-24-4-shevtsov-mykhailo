package moodtrace.episode;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class LoggingPushSender implements PushSender {

    @Override
    public void send(String token, String title, String body) {
        String shortToken = token.length() > 8 ? token.substring(0, 8) + "..." : token;
        log.info("PUSH -> {} : {} / {}", shortToken, title, body);
    }
}
