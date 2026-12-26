#include "settings.h"

#include <Preferences.h>

static const char* NS = "moodtrace";

void loadSettings(Settings& s) {
    Preferences p;
    p.begin(NS, false);
    s.ssid = p.getString("ssid", s.ssid);
    s.wifiPass = p.getString("wifipass", s.wifiPass);
    s.url = p.getString("url", s.url);
    s.email = p.getString("email", s.email);
    s.password = p.getString("password", s.password);
    s.device = p.getString("device", s.device);
    s.th.rest = p.getFloat("rest", s.th.rest);
    s.th.active = p.getFloat("active", s.th.active);
    s.th.step = p.getFloat("step", s.th.step);
    s.th.quality = p.getFloat("quality", s.th.quality);
    p.end();
}

void saveSettings(const Settings& s) {
    Preferences p;
    p.begin(NS, false);
    p.putString("ssid", s.ssid);
    p.putString("wifipass", s.wifiPass);
    p.putString("url", s.url);
    p.putString("email", s.email);
    p.putString("password", s.password);
    p.putString("device", s.device);
    p.putFloat("rest", s.th.rest);
    p.putFloat("active", s.th.active);
    p.putFloat("step", s.th.step);
    p.putFloat("quality", s.th.quality);
    p.end();
}

void resetSettings(Settings& s) {
    s = Settings();
    saveSettings(s);
}

bool applySetting(Settings& s, const String& key, const String& value) {
    Settings n = s;
    if (value.length() == 0 || value.length() > 100) return false;
    if (key == "ssid") n.ssid = value;
    else if (key == "wifipass") n.wifiPass = value;
    else if (key == "url") {
        if (!value.startsWith("http://") && !value.startsWith("https://")) return false;
        n.url = value;
    } else if (key == "email") n.email = value;
    else if (key == "password") n.password = value;
    else if (key == "device") n.device = value;
    else if (key == "rest") n.th.rest = value.toFloat();
    else if (key == "active") n.th.active = value.toFloat();
    else if (key == "step") n.th.step = value.toFloat();
    else if (key == "quality") n.th.quality = value.toFloat();
    else return false;
    if (!mood::validThresholds(n.th)) return false;
    s = n;
    saveSettings(s);
    return true;
}

void printSettings(const Settings& s) {
    Serial.printf("  ssid     = %s\r\n  url      = %s\r\n  email    = %s\r\n  device   = %s\r\n",
                  s.ssid.c_str(), s.url.c_str(), s.email.c_str(), s.device.c_str());
    Serial.printf("  rest     = %.2f g\r\n  active   = %.2f g\r\n  step     = %.2f g\r\n  quality  = %.2f\r\n",
                  s.th.rest, s.th.active, s.th.step, s.th.quality);
}