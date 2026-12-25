package moodtrace.settings;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;

public final class SettingsDtos {

    private SettingsDtos() {}

    public record SettingsRequest(@NotNull LocalTime eveningTime,
                                  @NotBlank @Size(max = 50) String timezone) {}

    public record SettingsResponse(LocalTime eveningTime, String timezone) {}

    public record FcmTokenRequest(@NotBlank @Size(max = 255) String token) {}
}
