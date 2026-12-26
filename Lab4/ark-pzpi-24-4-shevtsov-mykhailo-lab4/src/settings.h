// Device settings kept in non-volatile memory.
#pragma once
#include <Arduino.h>

#include "signal_logic.h"

struct Settings {
    String ssid = "Wokwi-GUEST";
    String wifiPass = "";
    String url = "http://host.wokwi.internal:8080";
    String email = "tracker@moodtrace.local";
    String password = "password123";
    String device = "MoodTrace Wokwi";
    mood::Thresholds th;
};

void loadSettings(Settings& s);
void saveSettings(const Settings& s);
void resetSettings(Settings& s);
// false: unknown key or value out of range (nothing changes)
bool applySetting(Settings& s, const String& key, const String& value);
void printSettings(const Settings& s);
