// HTTP client of the MoodTrace server. Used by the network task only.
#pragma once
#include <Arduino.h>

#include "packet.h"
#include "settings.h"

class Api {
public:
    explicit Api(const Settings& s) : cfg(s) {}
    // All methods return the HTTP status; a value <= 0 means no connection.
    int startSession(String& sessionId);
    int sendPacket(const String& sessionId, const mood::Packet& p);
    int stopSession(const String& sessionId);
    void forgetToken() { token = ""; }

private:
    const Settings& cfg;
    String token;
    int login();
    int post(const String& path, const uint8_t* body, size_t len, String* response);
    int authorized(const String& path, const uint8_t* body, size_t len, String* response);
};
